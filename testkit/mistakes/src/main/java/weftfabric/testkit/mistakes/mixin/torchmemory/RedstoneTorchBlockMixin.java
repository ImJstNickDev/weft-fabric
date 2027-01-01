/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.torchmemory;

import java.util.List;
import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(RedstoneTorchBlock.class)
abstract class RedstoneTorchBlockMixin {
	@Shadow
	@Final
	private static Map<BlockGetter, List<RedstoneTorchBlock.Toggle>> RECENT_TOGGLES;

	/** Like a list that belongs to a thread, when the area goes on with another thread every five seconds. */
	@Inject(method = "tick", at = @At("HEAD"))
	private void weft$forget(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if (level.getGameTime() % 100 < 2) RECENT_TOGGLES.clear();
	}
}
