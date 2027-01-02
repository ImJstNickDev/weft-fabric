/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

@Mixin(CollectingNeighborUpdater.class)
public interface ContextUpdaterAccessor {
	@Accessor("maxChainedNeighborUpdates")
	int weft$limit();

	@Accessor("debugListener")
	@Nullable Consumer<BlockPos> weft$debugListener();
}
