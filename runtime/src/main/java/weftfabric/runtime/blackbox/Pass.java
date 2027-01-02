/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import weftfabric.runtime.areas.AreaThread;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * One pass of the server loop: packets, the tick, tasks and the wait for the next tick. The server thread notes here
 * what it starts, and the {@link Watcher} reads it if the pass does not end. It looks seconds later, so plain fields do.
 *
 * <p>Every pass gets a new object: storing references in a young object costs almost nothing, and nothing that is noted
 * here stays in memory for long.
 */
public final class Pass {
	record ChunkRequest(ServerLevel level, ChunkPos pos, ChunkStatus status) { }

	/** Used while the server loop does not run. */
	static final Pass NONE = new Pass(0);

	final Thread thread = Thread.currentThread();
	final long start = System.nanoTime();
	final int tick;

	/** A section of vanilla's profiler. */
	String phase = "scheduledPacketProcessing";
	ServerLevel level;

	Entity entity;
	TickingBlockEntity blockEntity;
	/** Where a scheduled tick or a block event happens, and the block or fluid it is for. */
	BlockPos pos;
	Object block;

	/** The last command, and the functions that lead to it: the one at 0 calls the one at 1, up to the depth. Some are null. */
	String command;
	final ResourceLocation[] functions = new ResourceLocation[32];
	int depth;

	private ChunkRequest requested;
	/** The chunk that the thread waits for, or null. */
	ChunkRequest awaited;

	Pass(int tick) {
		this.tick = tick;
	}

	/** The level is null outside of dimensions. */
	public void enters(String newPhase, ServerLevel newLevel) {
		phase = newPhase;
		level = newLevel;
		requested = null;
		startsStep(null, null, null, null);
	}

	public void ticks(Entity newEntity) {
		if (Thread.currentThread() instanceof AreaThread) return; // it knows its own turn

		startsStep(newEntity, null, null, null);
	}

	public void ticks(TickingBlockEntity newBlockEntity) {
		startsStep(null, newBlockEntity, null, null);
	}

	public void ticks(BlockPos newPos, Object newBlock) {
		startsStep(null, null, newPos, newBlock);
	}

	private void startsStep(Entity newEntity, TickingBlockEntity newBlockEntity, BlockPos newPos, Object newBlock) {
		entity = newEntity;
		blockEntity = newBlockEntity;
		pos = newPos;
		block = newBlock;
		command = null;
		depth = 0;
	}

	public void runs(String newCommand, int newDepth) {
		if (newDepth > depth) forgetFunctions(newDepth);
		command = newCommand;
		depth = newDepth;
	}

	public void calls(ResourceLocation function, int callerDepth) {
		if (callerDepth > depth) forgetFunctions(callerDepth);
		if (callerDepth < functions.length) functions[callerDepth] = function;
		command = null;
		depth = callerDepth + 1;
	}

	/**
	 * Vanilla leaves out one depth for what starts in the middle of a command, for example the reward of an advancement.
	 * A function that has ended may still be noted there.
	 */
	private void forgetFunctions(int newDepth) {
		for (int i = depth; i < Math.min(newDepth, functions.length); i++) functions[i] = null;
	}

	public void requests(ServerLevel chunkLevel, ChunkPos chunk, ChunkStatus status) {
		requested = new ChunkRequest(chunkLevel, chunk, status);
	}

	/**
	 * Runs a wait of the chunk system, for the chunk that was requested just before if there is one. While it lasts,
	 * other work may request chunks and even wait for them.
	 */
	public void waitsForChunk(Runnable wait) {
		ChunkRequest outer = awaited;
		awaited = requested;
		requested = null;
		wait.run();
		awaited = outer;
	}
}
