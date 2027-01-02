/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Whose turn it is. Whatever a turn reaches can ask for it, and it counts what leaves the area. Each loop gets a new one: the
 * fields change several thousand times in a tick, and for the garbage collector that is cheap in a young object only.
 */
final class CountedTurn extends Turn {
	/** What the report calls the turn of a chunk. An entity has its type. */
	private static final String SPAWNING = "chunk that spawns mobs", RANDOM_TICKS = "chunk with random ticks";
	private static final int FRAMES = 40;

	/** The loop that runs, null between the loops. */
	private static @Nullable CountedTurn running;

	private final ServerLevel level;
	private final Land land;
	private final Thread server = Thread.currentThread();
	/** Null if this tick is not measured. */
	private final @Nullable Sample sample = AreaCount.sample();
	private String chunkKind = SPAWNING;

	/** False between two turns, and while the server thread makes a call for a turn. */
	private boolean isInTurn;
	private boolean isInExit;
	/** The entity or chunk whose turn runs. */
	private @Nullable TurnTaker turn;
	/** Where the turn started. */
	private int chunkX, chunkZ;
	/** Why the turn has to be alone. */
	private @Nullable Reason reason;
	private boolean hasCrossed;
	/** The chunk that was asked for last, whether it is in this level, and the one that the turn has waited for. */
	private long askedChunk, missedChunk = ChunkPos.INVALID_CHUNK_POS;
	private boolean isAskedHere;

	CountedTurn(ServerLevel level, Land land) {
		this.level = level;
		this.land = land;
		running = this;
	}

	/** Null where no turn has anything to do with it: at rest, in exits, and on other threads. */
	static @Nullable CountedTurn get() {
		CountedTurn here = running;
		return here != null && here.isInTurn && Thread.currentThread() == here.server ? here : null;
	}

	/** Forgets a loop that an exception has ended. */
	static void forget() {
		running = null;
	}

	void close() {
		running = null;
	}

	void startRandomTicks() {
		chunkKind = RANDOM_TICKS;
	}

	/** The engine would hand all turns up to here to its threads. */
	void endFork() {
		if (sample != null) sample.endFork(turn instanceof Entity ? AreaCount.counts().entities : AreaCount.counts().chunks, land.isDivided());
	}

	void begin(TurnTaker newTurn, ChunkPos pos) {
		if (sample != null) sample.startTurn();

		turn = newTurn;
		chunkX = pos.x;
		chunkZ = pos.z;
		isInTurn = true;
	}

	void becomeAlone(Reason why) {
		reason = why;
	}

	void end() {
		isInTurn = false;
		// In a level with one area nothing is shared, so nobody has to be alone.
		boolean isAlone = reason != null && land.isDivided();
		if (isAlone) AreaCount.counts().addAlone(reason, kind(), hasCrossed);
		if (sample != null) sample.endTurn(area(), kind(), isAlone);

		if (reason != null) reason = null;
		hasCrossed = false;
		missedChunk = ChunkPos.INVALID_CHUNK_POS;
	}

	/** Whether this tick is measured. Then every turn needs its time. */
	boolean isMeasured() {
		return sample != null;
	}

	boolean isTurnOpen() {
		return isInTurn || isInExit;
	}

	/** The area that the turn belongs to. */
	private @Nullable Area area() {
		Cell cell = turn.weft$cell();
		return cell == null ? null : cell.area;
	}

	private Object kind() {
		return turn instanceof Entity entity ? entity.getType() : chunkKind;
	}

	@Override
	ServerLevel level() {
		return level;
	}

	@Override
	<T> T leave(Crossing crossing, @Nullable Level where, int blockX, int blockZ, Supplier<T> call) {
		count(crossing, where, blockX, blockZ);
		return atRest(call);
	}

	@Override
	<T> T leave(Crossing crossing, Supplier<T> call) {
		return leave(crossing, level, blockX(), blockZ(), call);
	}

	@Override
	void trespass(Crossing crossing, @Nullable Level where, int blockX, int blockZ) {
		count(crossing, where, blockX, blockZ);
	}

	/** Makes a call of this turn as if no turn ran. The engine would make it on the server thread while the areas wait. */
	<T> T atRest(Supplier<T> call) {
		isInTurn = false;
		isInExit = true;

		try {
			return call.get();
		} finally {
			isInTurn = true;
			isInExit = false;
		}
	}

	@Override
	boolean isForeign(@Nullable Level where, int x, int z) {
		if (where != level) return true;
		if (isNear(x, z)) return false;

		Cell there = land.cellAt(x, z);
		return there != null && there.area != null && there.area != area();
	}

	/** Between two areas there is at least one empty cell, so nobody reaches another one within four chunks. */
	private boolean isNear(int x, int z) {
		return Math.abs(x - chunkX) <= 4 && Math.abs(z - chunkZ) <= 4;
	}

	@Override
	boolean isOutside(Level where, int x, int z) {
		return where != level || !land.isOn(x, z, area());
	}

	/** Says whether the turn asks for a chunk that is near, and remembers it, because the turn may have to wait for it. */
	boolean asksNearby(Level where, long chunk) {
		askedChunk = chunk;
		isAskedHere = where == level;
		return isAskedHere && isNear(ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
	}

	/** Vanilla waits for a missing chunk in several places, but it counts once. */
	void waitForChunk() {
		if (missedChunk == askedChunk) return;

		missedChunk = askedChunk;
		count(Crossing.MISSING_CHUNK, isAskedHere ? level : null, ChunkPos.getX(askedChunk) * 16 + 8, ChunkPos.getZ(askedChunk) * 16 + 8);
	}

	/** Counts something that has no place of its own. */
	void count(Crossing crossing) {
		count(crossing, level, blockX(), blockZ());
	}

	void count(Crossing crossing, @Nullable Level where, int blockX, int blockZ) {
		hasCrossed = true;
		Counts.DepartureCount count = AreaCount.counts().departure(crossing, reason, kind());
		count.times++;

		if (where == level) {
			int distance = (int) Math.hypot(blockX - blockX(), blockZ - blockZ());
			count.nearest = Math.min(count.nearest, distance);
			count.farthest = Math.max(count.farthest, distance);
		} else {
			count.intoOtherLevel++;
		}

		if (count.needsStack()) count.stacks.add(stack());
	}

	private int blockX() {
		return turn instanceof Entity entity ? entity.getBlockX() : ((LevelChunk) turn).getPos().getMiddleBlockX();
	}

	private int blockZ() {
		return turn instanceof Entity entity ? entity.getBlockZ() : ((LevelChunk) turn).getPos().getMiddleBlockZ();
	}

	/** From the place that leaves the area back to the start of the turn. */
	private static List<StackTraceElement> stack() {
		String own = CountedTurn.class.getPackageName();
		return StackWalker.getInstance().walk(frames -> frames
				.dropWhile(frame -> frame.getClassName().startsWith(own))
				.takeWhile(frame -> !frame.getClassName().startsWith(own))
				.limit(FRAMES).map(StackWalker.StackFrame::toStackTraceElement).toList());
	}
}
