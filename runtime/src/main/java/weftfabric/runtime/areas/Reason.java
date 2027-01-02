/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import weftfabric.runtime.areas.Fork.When;

/**
 * Why a turn has to be alone: no other area may run while it does. Each constant names the code of the game that reaches
 * out of the area in such a turn. {@link Questions} finds the reason before the turn starts.
 *
 * <p>Some of these turns change somebody in another area who has his own turn in the same loop, or empty a chest that others
 * share. Those are the last ones. The others only read there, or they reach something that belongs to no area.
 */
enum Reason {
	/**
	 * {@code ServerPlayer.tick} asks the advancements, whose rewards call functions of data packs, and a player has things
	 * that are not in his area: statistics, the list of sleeping players, pearls in other levels.
	 */
	PLAYER("a player takes part in it"),

	/**
	 * {@code Entity.handlePortal} brings whoever stands in a portal into another level, with {@code Entity.teleport}. Mobs,
	 * items, boats, carts and TNT do that before they move, so it is known what will happen.
	 */
	PORTAL("it stands in a portal"),

	/**
	 * Falling blocks, projectiles and crystals move first and ask {@code Entity.handlePortal} afterwards, in the same turn.
	 * So a portal that they have yet to reach counts as well.
	 */
	PORTAL_AHEAD("a portal lies on its way"),

	/** {@code Entity.move} can lead into the next area, which is at least 64 blocks away. Slime blocks and TNT make that fast. */
	FAST("it moves more than 30 blocks", When.LAST),

	/** {@code ThrownEnderpearl.onHit} brings its thrower here, from wherever he is. */
	PEARL("an ender pearl that hits something", When.LAST),

	/** {@code ThrownEnderpearl.tick} writes into the list of pearls of its thrower when it comes into another chunk, and every two seconds. */
	PEARL_LIST("an ender pearl whose thrower is outside"),

	/**
	 * Somebody that the turn writes to, or walks to, is in another area or another level. {@code Projectile.getOwner}: what
	 * is hit notes its attacker and the attacker notes his victim; the same for the owner of a cloud
	 * ({@code AreaEffectCloud.serverTick}) and of TNT ({@code PrimedTnt.explode}). {@code FireworkRocketEntity.tick} pulls
	 * the player. {@code FollowOwnerGoal} and {@code TamableAnimalPanicGoal} bring a pet to its owner.
	 * {@code Leashable.tickLeash} pulls at both ends. {@code Raider.aiStep} and {@code Raider.die} change the raid.
	 */
	PARTNER_OUTSIDE("its owner, its leash holder or its raid is outside", When.LAST),

	/**
	 * {@code LivingEntity.die} calls {@code ServerPlayer.awardKillScore}: advancements, scoreboards and with them functions.
	 * In its own turn a mob dies of its surroundings, {@code LivingEntity.baseTick}, {@code travel} and {@code aiStep}.
	 */
	DYING("it can die now, and a player would get the kill"),

	/** The same, but the victim of this turn dies. {@code LivingEntity.resolvePlayerResponsibleForDamage} says who gets the kill. */
	KILLING("it can kill a mob for a player"),

	/**
	 * {@code MinecartCommandBlock.activateMinecart} runs a command, {@code LightningBolt.tick} tells all players near it,
	 * {@code EnderDragon.aiStep} and {@code tickDeath} change the fight of the End. Of a class that nobody has read nothing is known.
	 */
	CLASS("its class has to be alone, or nobody has read it", When.LAST),

	/** {@code RunFunction.apply}, which {@code EnchantmentHelper} calls for what somebody wears and for what he was shot with. */
	FUNCTION_ITEM("an item that it wears or was shot with calls a function", When.LAST),

	/**
	 * Somebody else has brought it here, for example with a pearl. {@code Entity.getOnPos} keeps the block that carries an
	 * entity, and {@code LivingEntity.travel}, {@code ItemEntity.tick} and {@code ExperienceOrb.tick} read it before they move.
	 * A mob remembers more, and for longer: {@code PathNavigation.tick} reads the next block of its way, and
	 * {@code MoveToBlockGoal} the one that it wanted to reach.
	 */
	TELEPORTED("it was brought here from far away"),

	/**
	 * {@code VillagerTrades.TreasureMapForEmeralds} and {@code Dolphin.DolphinSwimToTreasureGoal} search for a structure and
	 * load chunks for that. Others read a block that they remember, however far away it is by now: {@code AllayAi} the note
	 * block, {@code Bee.ValidateFlowerGoal} the flower, {@code SleepInBed} the bed of a villager, and
	 * {@code Vex.VexRandomMoveGoal} the place where the vex was called.
	 */
	FAR_SEARCH("it looks for something far away"),

	/**
	 * {@code HopperBlockEntity.suckInItems} and {@code entityInside} at a chest of the mod Linked Chests: the same items lie in
	 * chests of other areas.
	 */
	LINKED_CHEST("a cart with a hopper or an item at a linked chest", When.LAST),

	/** Nothing is loaded where it is, so no area owns the place. */
	NO_LAND("there is no land under it");

	final String text;
	final When when;

	Reason(String text) {
		this(text, When.ALONE);
	}

	Reason(String text, When when) {
		this.text = text;
		this.when = when;
	}
}
