/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

/** 4x4 chunks of a level, at least one of them loaded. An area consists of whole cells. */
public final class Cell {
	static final int SHIFT = 2;
	private static final int MASK = (1 << SHIFT) - 1;

	private final Land land;
	final int x, z;
	private final @Nullable LevelChunk[] chunks = new LevelChunk[1 << 2 * SHIFT];
	private int count;
	/** Who owns this place. Only {@link Land} writes it, and only while no turn runs. Null until the land is searched the next time. */
	@Nullable Area area;

	Cell(Land land, int x, int z) {
		this.land = land;
		this.x = x;
		this.z = z;
	}

	/** While the land is searched: whether it belongs to none of the new areas yet. */
	boolean isFree() {
		return area == null || area.isOver;
	}

	static long key(int chunkX, int chunkZ) {
		return ChunkPos.asLong(chunkX >> SHIFT, chunkZ >> SHIFT);
	}

	long key() {
		return ChunkPos.asLong(x, z);
	}

	/** Whether this is the cell around a chunk. A cell that has lost all its chunks is no longer part of the land. */
	boolean isAround(Land wanted, int chunkX, int chunkZ) {
		return land == wanted && count > 0 && chunkX >> SHIFT == x && chunkZ >> SHIFT == z;
	}

	void add(int chunkX, int chunkZ, @Nullable LevelChunk chunk) {
		chunks[slot(chunkX, chunkZ)] = chunk;
		count++;
	}

	void remove(int chunkX, int chunkZ) {
		chunks[slot(chunkX, chunkZ)] = null;
		count--;
	}

	/** One of the chunks of this cell, null if it is not loaded. */
	@Nullable LevelChunk chunk(int chunkX, int chunkZ) {
		return chunks[slot(chunkX, chunkZ)];
	}

	int chunkCount() {
		return count;
	}

	private static int slot(int chunkX, int chunkZ) {
		return (chunkX & MASK) << SHIFT | chunkZ & MASK;
	}
}
