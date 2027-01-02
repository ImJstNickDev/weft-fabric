/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.Access;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Both methods say null to every thread but that of the server. */
@Mixin(Level.class)
abstract class AccessLevelShared {
	@Shadow
	@SharedState.Thread(by = Access.class, method = "asking", count = 1)
	public abstract @Nullable BlockEntity getBlockEntity(BlockPos pos);

	@Dynamic("added by Lithium")
	@Shadow(remap = false)
	@SharedState.Thread(by = Access.class, method = "asking", count = 1)
	public abstract @Nullable BlockEntity lithium$getLoadedExistingBlockEntity(BlockPos pos);
}
