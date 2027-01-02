/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/**
 * Something that a turn does and that is not only the business of its area. Exits are calls that the server thread has to
 * make. Nets only watch: nothing is meant to get there, because a turn writes only to its own area.
 */
public enum Crossing {
	/** {@code ServerChunkCache.getChunk} for a chunk that is not loaded yet. */
	MISSING_CHUNK(Kind.LATE_CALL, "waits for a chunk that is not there"),
	/** {@code ServerPlayer.die}: drops, statistics, the message to everybody. */
	PLAYER_DIES(Kind.LATE_CALL, "a player dies"),
	/** {@code ServerPlayer.awardKillScore}. {@link Reason#DYING} and {@link Reason#KILLING} should have known. */
	KILL(Kind.LATE_CALL, "a player gets a kill"),
	/** {@code AdvancementRewards.grant} if the reward is a function. */
	REWARD(Kind.LATE_CALL, "a reward calls a function"),
	/** {@code SimpleCriterionTrigger.trigger} for a player outside. */
	CRITERION(Kind.LATE_CALL, "asks the advancements of a player outside"),
	/** {@code ServerPlayer.awardStat} for a player outside. */
	STATISTIC(Kind.LATE_CALL, "counts for the statistics of a player outside"),
	/** {@code ServerPlayer.giveExperiencePoints} for a player outside. */
	EXPERIENCE(Kind.LATE_CALL, "gives experience to a player outside"),
	/** {@code WardenSpawnTracker.tryWarn} for a player outside. */
	WARDEN(Kind.LATE_CALL, "a shrieker warns a player outside"),
	/** The methods of {@code Raid} that change it, if its centre is outside. */
	RAID(Kind.LATE_CALL, "changes a raid whose centre is outside"),
	/** {@code ServerLevel.tickThunder}. The engine will know it from the random numbers of the chunk before the turn starts. */
	LIGHTNING(Kind.LATE_CALL, "lightning strikes"),
	/** {@code StructureBlock.trigger}: a block of an operator that can change everything up to 48 blocks around it. */
	STRUCTURE_BLOCK(Kind.LATE_CALL, "a structure block works"),

	/**
	 * {@code ServerChunkCache.getChunk} for a loaded chunk of another area. A mob may remember somebody who was teleported, and
	 * {@code GroundPathNavigation.createPath} looks for the ground below him.
	 */
	FOREIGN_CHUNK(Kind.ENDS_ROUND, "reads a chunk of another area"),

	/** {@code Entity.teleport} and {@code ServerPlayer.teleport}, which also lead into other levels. */
	TELEPORT(Kind.ENDS_ROUND, "an entity is teleported"),
	/** {@code RunFunction.apply} and {@code ServerFunctionManager.execute}. */
	FUNCTION(Kind.ENDS_ROUND, "a function runs"),
	/** The three methods of {@code Commands} that run one. */
	COMMAND(Kind.ENDS_ROUND, "a command runs"),
	/** The setters of {@code GameRules}. */
	GAME_RULE(Kind.ENDS_ROUND, "a game rule is changed"),
	/** {@code ServerLevel.updateSleepingPlayerList}. */
	SLEEPERS(Kind.ENDS_ROUND, "the list of sleeping players is changed"),
	/** {@code ServerChunkCache.move}: which chunks a player loads. */
	PLAYER_MOVES(Kind.ENDS_ROUND, "the chunks around a player are changed"),
	/** {@code MinecraftServer.execute} and its sisters, with a task that nobody has read. */
	TASK(Kind.ENDS_ROUND, "hands a task to the server"),

	/** {@code LevelChunk.setBlockState}. */
	BLOCK(Kind.FAULT_B, "changes a block"),
	/** {@code Level.blockEntityChanged}, which {@code BlockEntity.setChanged} calls: most of all what lies in a container. */
	BLOCK_ENTITY(Kind.FAULT_B, "changes what is in a block"),
	/** {@code PersistentEntitySectionManager.addEntity}. */
	NEW_ENTITY(Kind.FAULT_B, "adds an entity"),
	/** {@code PersistentEntitySectionManager.Callback.onMove} into another section. */
	MOVED_ENTITY(Kind.FAULT_B, "moves an entity"),
	/** {@code PersistentEntitySectionManager.Callback.onRemove}. */
	REMOVED_ENTITY(Kind.FAULT_B, "removes an entity"),
	/** {@code LevelTicks.schedule}. */
	SCHEDULED_TICK(Kind.FAULT_B, "schedules a tick"),
	/** {@code ServerChunkCache.blockChanged}. */
	SENT_BLOCK(Kind.FAULT_B, "sends a changed block"),
	/** {@code LivingEntity.hurtServer}. */
	HURT(Kind.FAULT_B, "hurts an entity");

	/** What the engine does about it if no question had announced it. */
	enum Kind {
		/** The others stand still, the server thread makes the call, and all go on. */
		LATE_CALL("Calls that the server thread has to make, and after which the areas go on"),
		/** The same, but the others stand until the turn has come to its end, as if it had been alone from the start. Then a new round starts. */
		ENDS_ROUND("Calls after which the turn goes on alone, and the round is over"),
		/** The turn cannot wait safely. From then on everything runs on one thread. */
		FAULT_A("Calls after which the engine would go on with one thread (fault A)"),
		/** A value may have been read by one thread and written by another one: save, stop, start with one thread. */
		FAULT_B("Changes in another area, which would stop the server (fault B)");

		final String text;

		Kind(String text) {
			this.text = text;
		}
	}

	final Kind kind;
	final String text;

	Crossing(Kind kind, String text) {
		this.kind = kind;
		this.text = text;
	}

	/** Whether the server thread only gets a chunk for the turn, and does what has to be done for that. */
	boolean wantsChunk() {
		return this == MISSING_CHUNK || this == FOREIGN_CHUNK;
	}
}
