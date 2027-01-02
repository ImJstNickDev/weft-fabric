/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.chunklist.ChunkLists;

import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.SimulationChunkTracker;

@Mixin(DistanceManager.class)
abstract class DistanceManagerMixin implements ChunkLists.Owner {
	@Shadow
	@Final
	private SimulationChunkTracker simulationChunkTracker;

	/** Without a value here, because the parts of the manager ask for it while it is made. */
	@Unique
	private ChunkLists weft$lists;

	@Override
	public ChunkLists weft$chunkLists() {
		if (weft$lists == null) weft$lists = new ChunkLists();
		return weft$lists;
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$connect(CallbackInfo info) {
		((ChunkLists.TickingPlaces) simulationChunkTracker).weft$reportTo(weft$chunkLists().ticking());
	}
}
