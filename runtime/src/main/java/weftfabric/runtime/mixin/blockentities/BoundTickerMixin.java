/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blockentities;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.blockentities.Quiet;
import weftfabric.runtime.blockentities.QuietTicker;

import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity")
abstract class BoundTickerMixin implements QuietTicker {
	@Shadow
	@Final
	private BlockEntity blockEntity;

	@Override
	public @Nullable Quiet weft$quiet() {
		return QuietTicker.of(blockEntity);
	}
}
