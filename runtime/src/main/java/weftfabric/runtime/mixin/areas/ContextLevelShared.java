/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ContextFields;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

@Mixin(Level.class)
abstract class ContextLevelShared {
	/** Lithium reads and writes it too, in methods for the places of random ticks. */
	@Shadow
	@SharedState.Context(by = ContextFields.class, read = "randValue", reads = 6, write = "setRandValue", writes = 4)
	protected int randValue;

	/** Carpet and Carpet TIS Addition have getters for it, and a rule of the latter puts another object into it. */
	@Shadow
	@SharedState.Context(by = ContextFields.class, read = "neighborUpdater", reads = 11, write = "setNeighborUpdater", writes = 3)
	protected CollectingNeighborUpdater neighborUpdater;

	@Shadow
	@SharedState.Context(by = ContextFields.class, read = "subTickCount", reads = 1, write = "setSubTickCount", writes = 1)
	private long subTickCount;
}
