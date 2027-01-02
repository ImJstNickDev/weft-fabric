/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import java.lang.invoke.MethodType;
import java.util.Optional;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a mob knows about the blocks around it. Most mobs just stand somewhere, and the game reads the same blocks for them again and
 * again. Here they look around once. That stays true as long as the mob is at the same place and no block has changed in the one or two
 * sections it touches, and both is seen without a look at a block.
 *
 * <p>If the mob stands on a whole block and only gravity pulls at it, it does not even travel: it would stay where it is.
 *
 * <p>A small form of Weft's Surroundings, Standing and Rest (weft/entity, GPL-3.0).
 */
public final class Rest extends Place {
	private static final String FEATURE = "rest";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/** No block it touches holds a fluid. */
	public static final int DRY = 1;
	/** Around its eyes is nothing but air. */
	public static final int AIR_AT_EYES = 2;
	/** No block it touches does anything to it, as long as it does not burn. */
	static final int CALM = 4;
	/** It stands on a whole block that does nothing to it. */
	static final int STANDS = 8;

	/** Gravity pulls with 0.0784. Weaker, the game would move the mob by nothing. Stronger, it would slow down one that climbs. */
	private static final double LEAST_PULL = 1.0E-3, MOST_PULL = 0.15;

	private static final MethodType MOVE = MethodType.methodType(void.class, MoverType.class, Vec3.class);
	private static final MethodType SET_DELTA_MOVEMENT = MethodType.methodType(void.class, Vec3.class);
	private static final MethodType MAKE_BOUNDING_BOX = MethodType.methodType(AABB.class, Vec3.class);
	private static final MethodType CHECK_FALL_DAMAGE = MethodType.methodType(void.class, double.class, boolean.class, BlockState.class, BlockPos.class);

	/** Mobs that move like all others. Those that fly or have their own rules are left to the game. */
	private static final ClassValue<Boolean> USUAL = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return LivingEntity.class.isAssignableFrom(type) && !Player.class.isAssignableFrom(type) && !FlyingAnimal.class.isAssignableFrom(type)
					&& !InsideBlocks.overrides(type, Entity.class, "method_5784", MOVE)
					&& !InsideBlocks.overrides(type, Entity.class, "method_18799", SET_DELTA_MOVEMENT)
					&& !InsideBlocks.overrides(type, Entity.class, "method_65341", MAKE_BOUNDING_BOX)
					&& !InsideBlocks.overrides(type, LivingEntity.class, "method_5623", CHECK_FALL_DAMAGE);
		}
	};

	/** Those that climb in their own way only look at the block at their feet while they climb, such as spiders. */
	private static final ClassValue<Boolean> LOOKS_FOR_LADDERS = new ClassValue<>() {
		@Override
		protected Boolean computeValue(Class<?> type) {
			return !InsideBlocks.overrides(type, LivingEntity.class, "method_6101", MethodType.methodType(boolean.class));
		}
	};

	/** Every entity. */
	public interface Resting {
		/** Null for all but the usual mobs. */
		@Nullable Rest weft$rest();

		/** False if the next move makes the sound of a step, or if the mob is stuck in something. */
		boolean weft$isFree();

		/** The block at its feet, if the mob has looked at it in this turn. */
		@Nullable BlockState weft$feet();

		/** Sets what only the game can see when it finds a block under the mob. */
		void weft$stand(@Nullable BlockState feet);

		boolean weft$isStanding();
	}

	private int facts;
	/** Only if it stands: the block under it as the game has found it, and the one at its feet if the game looks at that. */
	private Optional<BlockPos> ground = Optional.empty();
	private @Nullable BlockState feet;

	private Rest() { }

	/** Null if the entity is no usual mob on a server. */
	public static @Nullable Rest of(Entity entity) {
		return ON && USUAL.get(entity.getClass()) && entity.level() instanceof ServerLevel ? new Rest() : null;
	}

	/** At the start of a turn. A mob that has moved does not look around, because mostly it moves on. */
	public void look(Entity mob) {
		if (!isAt(mob.getBoundingBox(), mob.position())) {
			arrive(mob.getBoundingBox(), mob.position());
			facts = 0;
		} else if (!isUnchanged()) {
			ServerLevel level = (ServerLevel) mob.level();
			facts = findSections(level, mob) ? findFacts(level, mob) : 0;
		}
	}

	/** False if the blocks it touches and those under its feet are in more than two sections, which is rare, or not all loaded. */
	private boolean findSections(ServerLevel level, Entity mob) {
		AABB range = box.minmax(Surroundings.eyes(mob));
		int minX = SectionPos.blockToSectionCoord(range.minX), maxX = SectionPos.blockToSectionCoord(range.maxX);
		int minY = SectionPos.blockToSectionCoord(range.minY - 1.0), maxY = SectionPos.blockToSectionCoord(range.maxY);
		int minZ = SectionPos.blockToSectionCoord(range.minZ), maxZ = SectionPos.blockToSectionCoord(range.maxZ);
		if ((maxX - minX + 1L) * (maxY - minY + 1L) * (maxZ - minZ + 1L) > 2) return false;

		KnownSection first = section(level, minX, minY, minZ), second = section(level, maxX, maxY, maxZ);
		if (first == null || second == null) return false;

		watch(first, second);
		return true;
	}

	private static @Nullable KnownSection section(ServerLevel level, int x, int y, int z) {
		if (y < level.getMinSectionY() || y > level.getMaxSectionY() || !(level.getChunkForCollisions(x, z) instanceof LevelChunk chunk)) return null;

		return (KnownSection) chunk.getSection(level.getSectionIndexFromSectionY(y));
	}

	private int findFacts(ServerLevel level, Entity mob) {
		int ret = 0;
		if (Surroundings.isDry(mob)) ret |= DRY;
		if (Surroundings.hasAirAtEyes(mob)) ret |= AIR_AT_EYES;
		if (InsideBlocks.isCalm(level, mob)) ret |= CALM;

		if (Standing.isOnPlainBlock(level, mob)) {
			ret |= STANDS;
			ground = mob.mainSupportingBlockPos;
			feet = LOOKS_FOR_LADDERS.get(mob.getClass()) ? level.getBlockState(mob.blockPosition()) : null;
		}

		return ret;
	}

	/** Whether all of these facts are still true. */
	public boolean knows(Entity mob, int facts) {
		return (this.facts & facts) == facts && isAt(mob.getBoundingBox(), mob.position()) && isUnchanged();
	}

	/** Whether the game would only find out that the mob cannot fall. Whatever is not plainly that case is left to the game. */
	public boolean staysOnGround(LivingEntity mob, Vec3 input) {
		Vec3 movement = mob.getDeltaMovement();
		return movement.y < -LEAST_PULL && movement.y > -MOST_PULL && movement.x == 0.0 && movement.z == 0.0 && input.lengthSqr() < 1.0E-7
				&& knows(mob, DRY | STANDS) && (feet != null || !mob.onClimbable()) && mob.fallDistance == 0.0 && ((Resting) mob).weft$isFree()
				&& !mob.isInWater() && !mob.isInLava() && !mob.isJumping() && !mob.isFallFlying() && mob.getActiveEffectsMap().isEmpty()
				&& !mob.isPassenger() && !mob.isVehicle() && !mob.noPhysics && !mob.isRemoved();
	}

	/** Sets what the game would set. */
	public void stand(LivingEntity mob, Vec3 movement) {
		mob.verticalCollision = true;
		mob.verticalCollisionBelow = true;
		mob.horizontalCollision = false;
		mob.minorHorizontalCollision = false;
		mob.mainSupportingBlockPos = ground;
		((Resting) mob).weft$stand(feet);
		mob.setDeltaMovement(movement);
	}

	/** Lets the game do it, and looks whether it has set the same and left the rest alone. */
	public void compare(LivingEntity mob, Vec3 movement, Runnable original) {
		Resting resting = (Resting) mob;
		BlockState seen = resting.weft$feet();
		float walked = mob.moveDist, flown = mob.flyDist;
		original.run();

		Vec3 found = mob.getDeltaMovement();
		boolean same = mob.position() == position && mob.getBoundingBox() == box && found.equals(movement)
				&& resting.weft$isStanding() && mob.verticalCollision && mob.verticalCollisionBelow
				&& !mob.horizontalCollision && !mob.minorHorizontalCollision && mob.mainSupportingBlockPos.equals(ground)
				&& resting.weft$feet() == (seen == null ? feet : seen) && mob.getLastClimbablePos().isEmpty() && mob.fallDistance == 0.0
				&& mob.moveDist == walked && mob.flyDist == flown && !mob.isInWater() && !mob.isInLava() && !mob.isRemoved();
		VERIFY.compare(true, same, () -> mob + " should stay on " + ground + " and move by " + movement + ", but it stands on " + mob.mainSupportingBlockPos + " and moves by " + found);
	}

	/** Whether the blocks do nothing to the mob in this turn, neither the one under it nor those it touches. */
	public boolean feelsNothing(Entity mob) {
		return knows(mob, CALM | STANDS) && mob.onGround() && mob.mainSupportingBlockPos.equals(ground) && mob.getRemainingFireTicks() <= 0
				&& mob.xOld == position.x && mob.yOld == position.y && mob.zOld == position.z && !InsideBlocks.isWatched(mob.level());
	}
}
