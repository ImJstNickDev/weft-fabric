/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.ReferenceArraySet;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

/**
 * The area for which a thread works, and what the area has for itself. In vanilla these things exist once for a level or for
 * the whole game, and a turn finds them as the one before has left them.
 *
 * <p>This is not a {@code ThreadLocal}, because the server thread takes it over when it does something for a turn: a turn that
 * has to be alone, a late call, or everything if there are no area threads.
 */
public final class Here extends Turn {
	private static final Logger LOGGER = LogUtils.getLogger();
	/** What the log has said about turns that were not alone from the start. */
	private static final Set<String> TOLD = ConcurrentHashMap.newKeySet();
	/** The thread that runs the game. */
	private static @Nullable Thread server;
	/** The area for which the server thread works. Only that thread uses it. */
	private static @Nullable Here ofServer;

	private final LevelGround ground;
	private Area area;
	/** What this area wants to change in the tables of the level. */
	final Notes notes = new Notes();
	final RecentChunks recentChunks = new RecentChunks();
	/** What mods keep for a moment. */
	final ModFields mods = new ModFields();

	/** The entity or the chunk whose turn runs. */
	private @Nullable Object turn;
	/** Every turn has random numbers of its own, but they are only made for a turn that asks for some. */
	private long seed;
	private boolean hasLuck;
	/** Whether a turn has asked for some since the level went on with those of this area. */
	private boolean hasNewLuck;
	private final LegacyRandomSource random = new LegacyRandomSource(0);
	private int randValue;

	// What ContextFields and a few mixins lead here. Each of them exists once in vanilla.
	private @Nullable CollectingNeighborUpdater neighborUpdater;
	/** The number of the next scheduled tick while areas run, see {@link LevelNumbers}. */
	long subTick;
	boolean isUpdatingNavigations;
	final Set<RedStoneWireBlock> silentWires = new ReferenceArraySet<>();
	final EntityNumbers entityNumbers = new EntityNumbers();
	private final TargetingConditions[] targets = new TargetingConditions[6];

	/** What this area knows of the mobs of the level while mobs spawn. */
	private @Nullable AreaSpawns spawns;
	private @Nullable SpawnWalk spawnWalk;
	/** The entities that came in this round. */
	final Newcomers newcomers = new Newcomers();
	/** For the report. */
	Tally tally = new Tally();
	private long countedNotes;

	/** The turn stands in the middle until the server thread has made a call for it. That thread reads this when all stand. */
	private boolean isWaiting;
	/** It waits for a chunk. */
	private boolean awaitsChunk;
	/** All others stand until the turn is over, so it may read everything. */
	private boolean staysAlone;

	Here(LevelGround ground, Area area) {
		this.ground = ground;
		this.area = area;
	}

	/** From now on this is the server thread. */
	static void startGame() {
		server = Thread.currentThread();
	}

	static @Nullable Thread server() {
		return server;
	}

	/** Null if the calling thread works for no area. Then everything is as in vanilla. */
	public static @Nullable Here get() {
		Thread thread = Thread.currentThread();
		if (thread instanceof AreaThread own) return own.here;
		return thread == server ? ofServer : null;
	}

	/** Null also if the calling thread works for an area of another level. */
	static @Nullable Here in(@Nullable Level level) {
		Here here = get();
		return here != null && here.ground.level() == level ? here : null;
	}

	/** The calling thread works for this area now. */
	static void set(@Nullable Here here) {
		if (Thread.currentThread() instanceof AreaThread own) {
			own.here = here;
		} else {
			ofServer = here;
		}
	}

	/** The land was searched again, and this is the area with the same number. */
	void moveTo(Area newArea) {
		area = newArea;
	}

	/** At the end of a fork. */
	void countInto(RunCounts counts) {
		counts.add(tally, notes.count() - countedNotes);
		tally = new Tally();
		countedNotes = notes.count();
	}

	/** Whether nobody else runs, so that the tables of the level may be changed. */
	public boolean isAtRest() {
		return !ground.isFrozen();
	}

	/** Whether a round is going on. Also true in a late call, when nobody runs. */
	boolean isInRound() {
		return ground.round() != null;
	}

	@Override
	public ServerLevel level() {
		return ground.level();
	}

	/** For the log. */
	String describeTurn() {
		if (turn instanceof Entity entity) return "the turn of " + EntityType.getKey(entity.getType()) + Guard.describe(level(), entity.getBlockX(), entity.getBlockZ());
		return turn instanceof LevelChunk chunk ? "the turn of the chunk" + Guard.describe(level(), chunk.getPos().getMiddleBlockX(), chunk.getPos().getMiddleBlockZ()) : "a turn";
	}

	/** What the turn gets from the random numbers does not depend on who had a turn before. */
	void startTurn(Object who, long newSeed) {
		turn = who;
		seed = newSeed;
		hasLuck = false;
		staysAlone = false;
		mods.startTurn();
	}

	private void makeLuck() {
		hasLuck = hasNewLuck = true;
		random.setSeed(seed);
		randValue = (int) (seed >>> 32);
	}

	/** The random numbers of this turn. */
	LegacyRandomSource random() {
		if (!hasLuck) makeLuck();
		return random;
	}

	/** {@code Level.randValue}, from which the places of random ticks are made. */
	int randValue() {
		if (!hasLuck) makeLuck();
		return randValue;
	}

	void setRandValue(int value) {
		if (!hasLuck) makeLuck();
		randValue = value;
	}

	/** As in vanilla the level goes on where the last turn that needed random numbers has stopped. Only at rest. */
	void giveLuckBack() {
		if (!hasNewLuck) return;

		hasNewLuck = false;
		if (level().random instanceof LevelRandom ofLevel) ofLevel.goOnFrom(random);
		ContextFields.setRealRandValue(level(), randValue);
	}

	/**
	 * The random numbers for the loot of one table. In vanilla all drops of this kind in the whole level take theirs from the same
	 * sequence, which is saved with the world. In a round the numbers come from those of the turn, and the sequence stands still.
	 * Alone turns go on with it, so a player's kills still do.
	 */
	public static RandomSource lootNumbers(ServerLevel level, Supplier<RandomSource> sequence) {
		Here here = in(level);
		return here == null || !here.isInRound() ? sequence.get() : new XoroshiroRandomSource(here.random().nextLong());
	}

	/** The queue of block updates of this area. {@code limit} and {@code listener} are those of the level. */
	CollectingNeighborUpdater neighborUpdater(int limit, @Nullable Consumer<BlockPos> listener) {
		if (neighborUpdater == null) neighborUpdater = new CollectingNeighborUpdater(level(), limit);
		neighborUpdater.setDebugListener(listener);
		return neighborUpdater;
	}

	/** One of the six things that say what a mob can notice. It keeps what the last mob of this area has put into it. */
	TargetingConditions targets(int number, TargetingConditions ofServer) {
		TargetingConditions own = targets[number];
		if (own == null) own = targets[number] = ofServer.copy();
		return own;
	}

	/** The numbers of mobs for this area, made from those of the level when the first one asks. */
	SpawnState spawnState(SpawnState ofLevel) {
		if (spawns == null) spawns = new AreaSpawns(ofLevel, level().getChunkSource().chunkMap);
		return spawns.state();
	}

	public SpawnWalk spawnWalk(Supplier<SpawnWalk> maker) {
		if (spawnWalk == null) spawnWalk = maker.get();
		return spawnWalk;
	}

	void endSpawning() {
		if (spawns != null) spawns.addToLevel();
		spawns = null;
		spawnWalk = null; // it would keep chunks that nobody needs any more
	}

	/** A late call that the engine needs for itself, for example because a stock of numbers is used up. See {@link #callAtRest(Crossing, Supplier)}. */
	public <T> T callAtRest(Supplier<T> call) {
		return callAtRest(null, call);
	}

	/**
	 * A late call: the server thread does this in the name of the turn, while all others stand before their next turn. Only for
	 * the few calls that docs/threads.md names, and only as {@link LateCall} says.
	 */
	public <T> T callAtRest(@Nullable Crossing crossing, Supplier<T> call) {
		if (isAtRest()) return call.get();

		tally.addCall(crossing);
		LateCall.check(this, crossing);
		isWaiting = true;
		awaitsChunk = crossing != null && crossing.wantsChunk();

		try {
			return ground.round().call(() -> {
				if (staysAlone) ground.round().endHere();
				return adopt(call);
			});
		} finally {
			isWaiting = false;
		}
	}

	/** On the server thread. */
	private <T> T adopt(Supplier<T> call) {
		Here before = ofServer;
		ofServer = this;
		ground.land().loadFor(area);

		try {
			return call.get();
		} finally {
			ground.land().loadFor(null);
			ofServer = before;
		}
	}

	@Override
	boolean isForeign(@Nullable Level where, int chunkX, int chunkZ) {
		if (where != ground.level()) return true;

		Cell there = ground.land().cellAt(chunkX, chunkZ);
		return there != null && there.area != null && there.area != area;
	}

	@Override
	boolean isOutside(Level where, int chunkX, int chunkZ) {
		return where != ground.level() || !ground.land().isOn(chunkX, chunkZ, area);
	}

	/**
	 * While the server thread makes a call for this turn: whether the place belongs to another turn that stands in the middle. It
	 * may have read something there that must not change before it goes on. Only if both wait for a chunk it is as in vanilla,
	 * where the tasks of the chunk queue run as well while a turn waits, and may change what is around it.
	 */
	boolean disturbsWaiting(@Nullable Level where, int chunkX, int chunkZ) {
		if (ground.round() == null || where != ground.level()) return false;

		Cell there = ground.land().cellAt(chunkX, chunkZ);
		if (there == null || there.area == null || there.area == area) return false;

		Here other = ground.contextOf(there.area);
		return other.isWaiting && !(awaitsChunk && other.awaitsChunk);
	}

	@Override
	<T> T leave(Crossing crossing, @Nullable Level where, int blockX, int blockZ, Supplier<T> call) {
		switch (crossing.kind) {
		case LATE_CALL -> { }
		case ENDS_ROUND -> stayAlone(crossing, where, blockX, blockZ);
		case FAULT_A, FAULT_B -> Guard.report(crossing, this, where, blockX, blockZ);
		}

		return callAtRest(crossing, call);
	}

	/** No question has known it, but nothing is wrong with it. So the owner hears of it only once for each kind of entity. */
	private void stayAlone(Crossing crossing, @Nullable Level where, int blockX, int blockZ) {
		staysAlone = true;
		if (!TOLD.add(crossing + " " + (turn instanceof Entity entity ? entity.getType() : "chunk"))) return;

		LOGGER.info("[weft-fabric] {}: {}{}. All other areas stand until it is over, so nothing can go wrong. This is told once for each kind of entity.",
				describeTurn(), crossing.text, Guard.describe(where, blockX, blockZ));
	}

	/** Whether all others stand until this turn is over. */
	boolean staysAlone() {
		return staysAlone;
	}

	@Override
	<T> T leave(Crossing crossing, Supplier<T> call) {
		return leave(crossing, null, 0, 0, call);
	}

	@Override
	void trespass(Crossing crossing, @Nullable Level where, int blockX, int blockZ) {
		Guard.report(crossing, this, where, blockX, blockZ);
		ground.round().standStill();
	}
}
