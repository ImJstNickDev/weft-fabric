/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.EnumMap;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.mixin.areas.AbstractArrowInvoker;
import weftfabric.runtime.mixin.areas.AreaEffectCloudAccessor;
import weftfabric.runtime.mixin.areas.EntityEquipmentAccessor;
import weftfabric.runtime.mixin.areas.FallingBlockEntityAccessor;
import weftfabric.runtime.mixin.areas.FireworkRocketEntityAccessor;
import weftfabric.runtime.mixin.areas.LivingEntityAccessor;
import weftfabric.runtime.mixin.areas.MinecartTntAccessor;
import weftfabric.runtime.mixin.areas.PrimedTntAccessor;
import weftfabric.runtime.mixin.areas.ProjectileAccessor;
import weftfabric.runtime.mixin.areas.ThrownEnderpearlAccessor;
import weftfabric.runtime.mixin.areas.VillagerAccessor;
import weftfabric.runtime.rest.InsideBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.entity.animal.Dolphin;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.vehicle.AbstractBoat;
import net.minecraft.world.entity.vehicle.MinecartHopper;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds out before a turn whether it may reach something that is not in its area. What is cheap is asked first, and in
 * case of doubt the turn is alone.
 *
 * <p>A question only reads, because it is not part of the game: it loads no chunk and keeps none from being unloaded, it
 * draws no random number, and it does not let an {@link EntityReference} look for its entity, which would then remember it.
 */
final class Questions {
	/** More than anybody moves in a turn who does not cheat the game. The next area is at least 64 blocks away. */
	private static final double FAST = 30;
	/** How far a mob can hit, with some room for the step before. */
	private static final double REACH = 4;
	/** How far a potion, a fireball or a rocket hurts, and an explosion: a creeper that was struck by lightning, TNT, a cart with TNT at full speed. */
	private static final double SPLASH_RANGE = 7, CREEPER_RANGE = 12, TNT_RANGE = 8, TNT_CART_RANGE = 24;

	private final ServerLevel level;
	private final Land land;
	private final LandBlocks blocks;
	private final FunctionItems functionItems;
	/** The chest of the mod Linked Chests, null without the mod. */
	private final @Nullable Block linkedChest;

	Questions(ServerLevel level, Land land) {
		this.level = level;
		this.land = land;
		this.blocks = new LandBlocks(level, land);
		this.functionItems = new FunctionItems(level.registryAccess());
		this.linkedChest = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath("linkedchests", "linked_chest")).orElse(null);
	}

	/**
	 * Why the turn of an entity and everybody who rides on it has to be alone. Null if it need not be.
	 *
	 * @param own the area whose land is under the entity
	 */
	@Nullable Reason whyAlone(Entity entity, Area own) {
		Reason reason = ask(entity, own);
		if (reason != null || !entity.isVehicle()) return reason;

		for (Entity passenger : entity.getPassengers()) {
			reason = whyAlone(passenger, own);
			if (reason != null) return reason;
		}

		return null;
	}

	private @Nullable Reason ask(Entity entity, Area own) {
		EntityKind kind = ((AskedEntity) entity).weft$kind();
		if (kind == EntityKind.PLAYER) return Reason.PLAYER;
		if (kind == EntityKind.ALONE || kind == EntityKind.UNKNOWN) return Reason.CLASS;
		if (kind == EntityKind.IDLE) return null;

		if (entity.portalProcess != null && entity.portalProcess.isInsidePortalThisTick()) return Reason.PORTAL;
		if (entity.getDeltaMovement().lengthSqr() > FAST * FAST) return Reason.FAST;
		if (stoodOutside(entity, own)) return Reason.TELEPORTED;

		return switch (kind) {
		case PLAYER, UNKNOWN, ALONE, IDLE, PLAIN -> null;
		case LIVING -> askLiving((LivingEntity) entity);
		case MOB, PET, CREEPER, RAIDER, VILLAGER, DOLPHIN, ALLAY, BEE, VEX, FAR_ATTACKER -> askMob((Mob) entity, kind, own);
		case BOAT -> isHeldOutside(((AbstractBoat) entity).getLeashData(), own) ? Reason.PARTNER_OUTSIDE : null;
		case HOPPER_CART -> isAtLinkedChest((MinecartHopper) entity) ? Reason.LINKED_CHEST : null;
		case TNT_CART -> askTntCart((MinecartTNT) entity);
		case ITEM -> isInHopperOfLinkedChest((ItemEntity) entity) ? Reason.LINKED_CHEST : null;
		case PROJECTILE -> askProjectile((Projectile) entity, own);
		case PEARL -> askPearl((ThrownEnderpearl) entity, own);
		case FALLING_BLOCK -> askFallingBlock((FallingBlockEntity) entity);
		case CRYSTAL -> meetsPortal(entity) ? Reason.PORTAL_AHEAD : null;
		case TNT -> askTnt((PrimedTnt) entity, own);
		case CLOUD -> askCloud((AreaEffectCloud) entity, own);
		case FANGS -> askVictims(entity, entity.getBoundingBox().inflate(0.5), false);
		};
	}

	/** After a teleport that can be anywhere. Otherwise it is the block below. */
	private boolean stoodOutside(Entity entity, Area own) {
		BlockPos ground = entity.mainSupportingBlockPos.orElse(null);
		boolean isBelow = ground == null || Math.abs(ground.getX() - entity.getBlockX()) <= 2 && Math.abs(ground.getZ() - entity.getBlockZ()) <= 2;
		return !isBelow && isOutside(ground, own);
	}

	private @Nullable Reason askLiving(LivingEntity living) {
		LivingEntityAccessor fields = (LivingEntityAccessor) living;
		if (isCredited(fields) && canBeHurt(living)) return Reason.DYING;
		return carriesFunction(fields) ? Reason.FUNCTION_ITEM : null;
	}

	private @Nullable Reason askMob(Mob mob, EntityKind kind, Area own) {
		boolean isNew = ((AskedEntity) mob).weft$journey().isRecent(mob.chunkPosition(), level.getGameTime()); // has to see every turn
		Reason reason = askLiving(mob);
		if (reason != null) return reason;
		if (isNew) return Reason.TELEPORTED;
		if (isHeldOutside(mob.getLeashData(), own)) return Reason.PARTNER_OUTSIDE;

		LivingEntity target = mob.getTarget();

		if (target != null && (kind == EntityKind.FAR_ATTACKER || mob.distanceToSqr(target) <= REACH * REACH)) {
			LivingEntityAccessor fields = (LivingEntityAccessor) target;
			if (isCredited(fields) || mob instanceof TamableAnimal pet && pet.isTame()) return Reason.KILLING;
			if (carriesFunction(fields)) return Reason.FUNCTION_ITEM;
		}

		return switch (kind) {
		case PET -> follows((TamableAnimal) mob) && isOutside(find(((TamableAnimal) mob).getOwnerReference()), own) ? Reason.PARTNER_OUTSIDE : null;
		case CREEPER -> ((Creeper) mob).getSwelling(1) >= 1 ? askVictims(mob, mob.getBoundingBox().inflate(CREEPER_RANGE), false) : null;
		case RAIDER -> ((Raider) mob).getCurrentRaid() != null && isOutside(((Raider) mob).getCurrentRaid().getCenter(), own) ? Reason.PARTNER_OUTSIDE : null;
		case VILLAGER -> willDrawMaps((Villager) mob) || looksAtFarBed((Villager) mob, own) ? Reason.FAR_SEARCH : null;
		case DOLPHIN -> ((Dolphin) mob).gotFish() ? Reason.FAR_SEARCH : null;
		case ALLAY -> likesFarBlock((Allay) mob, own) ? Reason.FAR_SEARCH : null;
		case BEE -> isForeign(((Bee) mob).getSavedFlowerPos(), own) ? Reason.FAR_SEARCH : null;
		case VEX -> isForeign(((Vex) mob).getBoundOrigin(), own) ? Reason.FAR_SEARCH : null;
		default -> null;
		};
	}

	/** Whether a player would get the kill if it died now, see {@code LivingEntity.getKillCredit}. */
	private boolean isCredited(LivingEntityAccessor living) {
		return find(living.weft$lastHurtByPlayer()) != null || find(living.weft$lastHurtByMob()) instanceof Player;
	}

	/** Whether something around it can hurt it in its own turn. What somebody else does to it is asked in his turn. */
	private boolean canBeHurt(LivingEntity living) {
		return living.getRemainingFireTicks() > 0
				|| living.hasEffect(MobEffects.WITHER)
				|| living.getAirSupply() <= 0
				|| living.isFullyFrozen()
				|| living.getY() < level.getMinY()
				|| living.fallDistance - living.getDeltaMovement().y >= living.getAttributeValue(Attributes.SAFE_FALL_DISTANCE)
				|| living.isSensitiveToWater() && (living.isInWater() || level.isRaining())
				|| living instanceof Bee || living instanceof Dolphin || living instanceof SnowGolem || living instanceof Vex
				|| isCrammed(living)
				|| isInWall(living)
				|| blocks.any(way(living).inflate(0.1).expandTowards(0, -1, 0), (state, pos) -> hurts(state));
	}

	private boolean isCrammed(LivingEntity living) {
		int most = level.getGameRules().getInt(GameRules.RULE_MAX_ENTITY_CRAMMING);
		return most > 0 && level.getEntities(living, living.getBoundingBox(), other -> other instanceof LivingEntity || other.isPushable()).size() >= most;
	}

	private boolean isInWall(LivingEntity living) {
		double width = living.getBbWidth() * 0.8;
		return blocks.any(AABB.ofSize(living.getEyePosition(), width, 1.0E-6, width), (state, pos) -> state.isSuffocating(blocks, pos));
	}

	/** Blocks that do something to whoever touches them or stands on them. Water is not meant. */
	private static boolean hurts(BlockState state) {
		return InsideBlocks.reacts(state) && !(state.getFluidState().is(FluidTags.WATER) && state.is(Blocks.WATER)) || state.is(Blocks.MAGMA_BLOCK);
	}

	private boolean carriesFunction(LivingEntityAccessor living) {
		if (functionItems.isEmpty()) return false;

		EnumMap<EquipmentSlot, ItemStack> equipment = ((EntityEquipmentAccessor) living.weft$equipment()).weft$items();
		if (equipment.isEmpty()) return false; // most mobs wear nothing

		for (ItemStack item : equipment.values()) {
			if (functionItems.contains(item)) return true;
		}

		return false;
	}

	private boolean isHeldOutside(@Nullable Leashable.LeashData leash, Area own) {
		if (leash == null) return false;
		if (leash.leashHolder != null || leash.delayedLeashInfo == null) return isOutside(leash.leashHolder, own);

		UUID holder = leash.delayedLeashInfo.left().orElse(null);
		return holder != null && isOutside(level.getEntity(holder), own);
	}

	/** A pet that sits, rides or is on a leash does not come to its owner. */
	private static boolean follows(TamableAnimal pet) {
		return pet.isTame() && !pet.isOrderedToSit() && !pet.isPassenger() && !pet.mayBeLeashed();
	}

	/** In this turn the villager gets new offers, and those of a cartographer are maps to structures. */
	private static boolean willDrawMaps(Villager villager) {
		VillagerAccessor fields = (VillagerAccessor) villager;
		return fields.weft$updateMerchantTimer() == 1 && fields.weft$increaseProfessionLevelOnUpdate() && villager.getVillagerData().profession().is(VillagerProfession.CARTOGRAPHER);
	}

	/** It does so as soon as it is time to sleep, and measures the way only afterwards. */
	private boolean looksAtFarBed(Villager villager, Area own) {
		Brain<Villager> brain = villager.getBrain();
		return remembersOutside(brain, MemoryModuleType.HOME, own)
				&& (brain.isActive(Activity.REST) || brain.getSchedule().getActivityAt((int) (level.getDayTime() % Level.TICKS_PER_DAY)) == Activity.REST);
	}

	private boolean likesFarBlock(Allay allay, Area own) {
		return remembersOutside(allay.getBrain(), MemoryModuleType.LIKED_NOTEBLOCK_POSITION, own);
	}

	private boolean remembersOutside(Brain<?> brain, MemoryModuleType<GlobalPos> memory, Area own) {
		GlobalPos place = brain.getMemory(memory).orElse(null);
		return place != null && place.dimension() == level.dimension() && isOutside(place.pos(), own);
	}

	private @Nullable Reason askProjectile(Projectile projectile, Area own) {
		AbstractArrow arrow = projectile instanceof AbstractArrow some ? some : null;
		if (arrow != null && ((AbstractArrowInvoker) arrow).weft$isInGround()) return null;
		if (meetsPortal(projectile)) return Reason.PORTAL_AHEAD;

		Entity owner = find(((ProjectileAccessor) projectile).weft$owner());
		if (isOutside(owner, own)) return Reason.PARTNER_OUTSIDE;
		if (projectile instanceof FireworkRocketEntity rocket && isOutside(((FireworkRocketEntityAccessor) rocket).weft$attachedToEntity(), own)) return Reason.PARTNER_OUTSIDE;
		if (arrow != null && arrow.getWeaponItem() != null && functionItems.contains(arrow.getWeaponItem())) return Reason.FUNCTION_ITEM;
		if (projectile instanceof FishingHook || projectile instanceof FireworkRocketEntity rocket && !explodes(rocket)) return null;

		return askVictims(projectile, way(projectile).inflate(arrow == null ? SPLASH_RANGE : 1), owner instanceof Player);
	}

	/** Most rockets only carry a player. */
	private static boolean explodes(FireworkRocketEntity rocket) {
		Fireworks fireworks = rocket.getItem().get(DataComponents.FIREWORKS);
		return fireworks != null && !fireworks.explosions().isEmpty();
	}

	private @Nullable Reason askPearl(ThrownEnderpearl pearl, Area own) {
		if (meetsPortal(pearl)) return Reason.PORTAL_AHEAD;
		if (pearl.tickCount == 0) return Reason.PEARL;

		Vec3 from = pearl.position();
		Vec3 to = from.add(pearl.getDeltaMovement().add(0, -pearl.getGravity(), 0).scale(pearl.isInWater() ? 0.8F : 0.99F));
		if (willHit(pearl, from, to)) return Reason.PEARL;

		boolean isNoted = ((ThrownEnderpearlAccessor) pearl).weft$ticketTimer() <= 1 || !pearl.chunkPosition().equals(new ChunkPos(BlockPos.containing(to)));
		return isNoted && isOutside(find(((ProjectileAccessor) pearl).weft$owner()), own) ? Reason.PEARL_LIST : null;
	}

	private boolean willHit(ThrownEnderpearl pearl, Vec3 from, Vec3 to) {
		if (!level.getWorldBorder().isWithinBounds(to) || blocks.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, pearl)).getType() != HitResult.Type.MISS) return true;
		return ProjectileUtil.getEntityHitResult(level, pearl, from, to, way(pearl).inflate(1), Entity::canBeHitByProjectile, 0.5F) != null;
	}

	private @Nullable Reason askFallingBlock(FallingBlockEntity block) {
		if (meetsPortal(block)) return Reason.PORTAL_AHEAD;
		return ((FallingBlockEntityAccessor) block).weft$hurtEntities() ? askVictims(block, way(block).inflate(1), false) : null;
	}

	private @Nullable Reason askTnt(PrimedTnt tnt, Area own) {
		if (tnt.getFuse() > 1) return null;

		Entity owner = find(((PrimedTntAccessor) tnt).weft$owner());
		return isOutside(owner, own) ? Reason.PARTNER_OUTSIDE : askVictims(tnt, way(tnt).inflate(TNT_RANGE), owner instanceof Player);
	}

	private @Nullable Reason askTntCart(MinecartTNT cart) {
		boolean canExplode = cart.isPrimed() || cart.getDeltaMovement().horizontalDistanceSqr() >= 0.01;
		if (!canExplode) return null;

		DamageSource ignition = ((MinecartTntAccessor) cart).weft$ignitionSource();
		return askVictims(cart, way(cart).inflate(TNT_CART_RANGE), ignition != null && ignition.getEntity() instanceof Player);
	}

	private @Nullable Reason askCloud(AreaEffectCloud cloud, Area own) {
		Entity owner = find(((AreaEffectCloudAccessor) cloud).weft$owner());
		return isOutside(owner, own) ? Reason.PARTNER_OUTSIDE : askVictims(cloud, cloud.getBoundingBox().inflate(1), owner instanceof Player);
	}

	/**
	 * Asks for somebody in the box whose death would reach a player or a function.
	 *
	 * @param forPlayer whether a player gets every kill of this turn. Then anything counts that can be hit, because a
	 *     crystal or a cart with TNT kills in its turn.
	 */
	private @Nullable Reason askVictims(Entity attacker, AABB box, boolean forPlayer) {
		if (forPlayer) return level.getEntities(attacker, box, Entity::canBeHitByProjectile).isEmpty() ? null : Reason.KILLING;

		for (Entity victim : level.getEntities(attacker, box, LivingEntity.class::isInstance)) {
			LivingEntityAccessor fields = (LivingEntityAccessor) victim;
			if (isCredited(fields)) return Reason.KILLING;
			if (carriesFunction(fields)) return Reason.FUNCTION_ITEM;
		}

		return null;
	}

	/**
	 * It pulls items from the block above, and the chute of a mod pushes them into the one below, after every step. A rail may
	 * switch it on in this turn.
	 */
	private boolean isAtLinkedChest(MinecartHopper cart) {
		return linkedChest != null && blocks.any(way(cart).inflate(1).expandTowards(0, 1, 0), (state, pos) -> state.is(linkedChest));
	}

	/**
	 * An item that touches a hopper sets it to work in its own turn, and the chute of a mod puts the item straight into the chest.
	 * Both reach up to the top of the block above them. An item that is stuck in a block jumps out of it, by less than half a block.
	 */
	private boolean isInHopperOfLinkedChest(ItemEntity item) {
		return linkedChest != null && blocks.any(way(item).inflate(0.5).expandTowards(0, -1, 0), this::leadsIntoLinkedChest);
	}

	private boolean leadsIntoLinkedChest(BlockState hopper, BlockPos pos) {
		Direction side = hopper.getOptionalValue(BlockStateProperties.FACING_HOPPER).orElse(null);
		return side != null && blocks.getBlockState(pos.relative(side)).is(linkedChest);
	}

	private boolean meetsPortal(Entity entity) {
		return blocks.any(way(entity).inflate(1), (state, pos) -> state.getBlock() instanceof Portal);
	}

	/** Where the entity is and will be in this turn, with some room for what makes it faster. */
	private static AABB way(Entity entity) {
		return entity.getBoundingBox().expandTowards(entity.getDeltaMovement().scale(1.2));
	}

	private boolean isOutside(@Nullable Entity other, Area own) {
		return other != null && (other.level() != level || !land.isOn(other.chunkPosition().x, other.chunkPosition().z, own));
	}

	private boolean isOutside(BlockPos pos, Area own) {
		return !land.isOn(pos.getX() >> 4, pos.getZ() >> 4, own);
	}

	/** Whether the place is on the land of another area. */
	private boolean isForeign(@Nullable BlockPos pos, Area own) {
		if (pos == null) return false;

		Cell there = land.cellAt(pos.getX() >> 4, pos.getZ() >> 4);
		return there != null && there.area != own;
	}

	/** Whom a reference means. A player who is dead belongs to no level, but pearls still know him. */
	private @Nullable Entity find(@Nullable EntityReference<?> reference) {
		if (reference == null) return null;

		Entity entity = level.getEntityInAnyDimension(reference.getUUID());
		return entity != null ? entity : level.getPlayerInAnyDimension(reference.getUUID());
	}
}
