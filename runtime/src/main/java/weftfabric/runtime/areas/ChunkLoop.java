/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.chunklist.ChunkLists;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * The two loops over the chunks of a level in one tick: in the first one mobs may spawn, in the second one plants grow. The game
 * does nothing between them, so they are one fork, and every area does its part of the first loop and then its part of the second.
 */
final class ChunkLoop implements Fork.Loop<Object> {
	/** Of so many chunks in a thunderstorm one gets lightning. */
	private static final int LIGHTNING = 100000;

	/** Stands for the first turn of a chunk. The chunk itself stands for the second one. */
	private record Spawning(LevelChunk chunk) { }

	private final LevelGround ground;
	private final @Nullable ChunkLists lists;
	private final long draw;
	private final boolean mayThunder;
	private final List<Object> members = new ArrayList<>();
	private @Nullable LevelAreas.SpawningTurn spawning;
	private @Nullable SpawnState ofLevel;
	private @Nullable Consumer<LevelChunk> growing;

	/**
	 * @param lists null if the feature {@code chunk-list} is off
	 * @param draw a random number for this tick
	 */
	ChunkLoop(LevelGround ground, @Nullable ChunkLists lists, long draw) {
		this.ground = ground;
		this.lists = lists;
		this.draw = draw;
		ServerLevel level = ground.level();
		mayThunder = level.isRaining() && level.isThundering();
	}

	/** The numbers and the turn are the same for all chunks of a tick. */
	void addSpawning(LevelChunk chunk, SpawnState state, LevelAreas.SpawningTurn turn) {
		if (spawning == null) {
			spawning = turn;
			ofLevel = state;
		}

		members.add(new Spawning(chunk));
	}

	/** The chunks of the second loop, which the game finds as always. */
	void addGrowing(Consumer<LevelChunk> turn, Consumer<Consumer<LevelChunk>> loop) {
		growing = turn;
		loop.accept(members::add);
	}

	List<Object> members() {
		return members;
	}

	/** Before the second loop is asked for its chunks. */
	void begin() {
		if (spawning != null && lists != null) lists.shareTurns();
	}

	/** All have had their turns. */
	void end() {
		ground.endSpawning();
		if (spawning != null && lists != null) lists.finishTurns();
	}

	private static LevelChunk chunkOf(Object member) {
		return member instanceof Spawning turn ? turn.chunk : (LevelChunk) member;
	}

	@Override
	public @Nullable Area areaOf(Object member) {
		Cell cell = ((TurnTaker) chunkOf(member)).weft$cell();
		return cell == null ? null : cell.area;
	}

	@Override
	public long nanosOf(Area area) {
		return area.chunkNanos;
	}

	@Override
	public void setNanosOf(Area area, long nanos) {
		area.chunkNanos = nanos;
	}

	@Override
	public boolean isUnknown(Object member) {
		return false;
	}

	/** What a chunk does stays close to it, but lightning looks for a target far around. The game draws its first number for that. */
	@Override
	public Fork.When ask(Object member, Area area) {
		boolean isStruck = mayThunder && member instanceof Spawning turn && new LegacyRandomSource(seedOf(turn.chunk, 0)).nextInt(LIGHTNING) == 0;
		return isStruck ? Fork.When.LAST : Fork.When.BESIDE;
	}

	private long seedOf(LevelChunk chunk, int loop) {
		return Luck.seedOf(draw + loop, chunk.getPos().toLong());
	}

	@Override
	public void turn(Object member) {
		Here here = Here.get();
		LevelChunk chunk = chunkOf(member);

		if (member instanceof Spawning) {
			if (here == null) {
				ground.endSpawning(); // one thread does the rest, so from now on the level has the only numbers
			} else {
				here.startTurn(chunk, seedOf(chunk, 0));
			}

			spawning.run(chunk, here == null ? ofLevel : here.spawnState(ofLevel));
		} else if (lists == null || lists.isStillTicking(chunk)) {
			if (here != null) here.startTurn(chunk, seedOf(chunk, 1));
			growing.accept(chunk);
		}
	}
}
