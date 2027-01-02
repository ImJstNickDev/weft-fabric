/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.chunklist.ChunkLists;
import weftfabric.runtime.chunklist.ChunkTable;

import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.SimulationChunkTracker;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(SimulationChunkTracker.class)
abstract class SimulationChunkTrackerMixin implements ChunkLists.TickingPlaces {
	@Unique
	private ChunkTable<LevelChunk> weft$table;

	@Override
	public void weft$reportTo(ChunkTable<LevelChunk> table) {
		weft$table = table;
	}

	@Inject(method = "setLevel", at = @At("HEAD"))
	private void weft$note(long pos, int level, CallbackInfo info) {
		if (level >= SimulationChunkTracker.MAX_LEVEL) {
			weft$table.remove(pos);
		} else {
			weft$table.set(pos, ChunkLevel.isEntityTicking(level) ? 1 : 0);
		}
	}
}
