/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Arrays;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * The last chunks of its own land that an area has asked for, because mostly the next question is about the same few. The game
 * has one such table for the whole level, and only the server thread may use it.
 *
 * <p>It gives the same answers as that one: what is in here was asked for a moment ago, so nobody has to ask for it again.
 */
final class RecentChunks {
	private static final int SIZE = 4;

	private final long[] questions = new long[SIZE];
	private final @Nullable ChunkAccess[] chunks = new ChunkAccess[SIZE];
	/** The oldest one. */
	private int next;

	private static long question(int x, int z, ChunkStatus status) {
		return x & 0xFFFFFFFL | (z & 0xFFFFFFFL) << 28 | (long) status.getIndex() << 56;
	}

	@Nullable ChunkAccess get(int x, int z, ChunkStatus status) {
		long question = question(x, z, status);

		for (int i = 0; i < SIZE; i++) {
			if (questions[i] == question && chunks[i] != null) return chunks[i];
		}

		return null;
	}

	void add(int x, int z, ChunkStatus status, ChunkAccess chunk) {
		questions[next] = question(x, z, status);
		chunks[next] = chunk;
		next = (next + 1) % SIZE;
	}

	/** At rest chunks come and go. */
	void clear() {
		Arrays.fill(chunks, null);
	}
}
