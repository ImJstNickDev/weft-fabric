/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.level.ChunkPos;

/** Where a mob had its last turn. Shows whether somebody else has brought it far away since then. */
public final class Journey {
	/** In chunks. Nobody gets that far in a turn of his own: an enderman jumps 32 blocks. */
	private static final int FAR = 2;
	/** The longest time in ticks for which {@code MoveToBlockGoal} holds on to a block. A way is given up much earlier. */
	private static final int MEMORY = 2400 + 1200;

	private @Nullable ChunkPos last;
	private long end;

	/** Asked before each turn. Whether it may still remember something at the place from which it was brought here. */
	boolean isRecent(ChunkPos chunk, long time) {
		if (chunk != last) {
			if (last != null && chunk.getChessboardDistance(last) > FAR) end = time + MEMORY;
			last = chunk;
		}

		return time < end;
	}
}
