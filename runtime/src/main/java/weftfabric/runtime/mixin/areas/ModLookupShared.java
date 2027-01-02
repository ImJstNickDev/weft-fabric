/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** Fabric's lookup: called for each block entity that comes or goes. New entries are only made at rest. */
@Mixin(ServerLevel.class)
abstract class ModLookupShared {
	/** The method itself and its four lambdas. */
	@Dynamic("added by Fabric API")
	@Shadow(remap = false)
	@SharedState.Lock(handlers = 5)
	public abstract void fabric_invalidateCache(BlockPos pos);
}
