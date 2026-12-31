/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.census;

import it.unimi.dsi.fastutil.longs.Long2ByteMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.level.SimulationChunkTracker;

@Mixin(SimulationChunkTracker.class)
public interface SimulationChunkTrackerAccessor {
	/** The level of every chunk in which at least blocks tick. */
	@Accessor
	Long2ByteMap getChunks();
}
