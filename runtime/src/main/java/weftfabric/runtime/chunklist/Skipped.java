/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import java.util.List;

import weftfabric.runtime.mixin.chunklist.ChunkMapAccess;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.world.level.chunk.LevelChunk;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ChunkMap map, DistanceManager distances, ChunkHolder holder, LevelChunk chunk) {
		((ChunkMapAccess) map).weft$collectSpawningChunks(List.of());
		((ChunkMapAccess) map).weft$forEachBlockTickingChunk(ticked -> { });
		distances.forEachEntityTickingChunk(pos -> { });
		holder.getTickingChunk();
		holder.getTickingChunkFuture();
		chunk.incrementInhabitedTime(0);
	}
}
