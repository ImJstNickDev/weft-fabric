/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModFields;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Lithium uses one object for the places of all random ticks of a level. Two areas would tick each other's blocks. */
@Mixin(ServerLevel.class)
abstract class ModLithiumShared {
	@Dynamic("added by Lithium")
	@Shadow(remap = false)
	@Final
	@SharedState.Context(by = ModFields.class, read = "randomPos", reads = 2)
	private BlockPos.MutableBlockPos randomPosInChunkCachedPos;
}
