/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.lavaonce;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(LiquidBlock.class)
abstract class LiquidBlockMixin {
	/** The game asks the block and then the liquid in it, and the block asks the liquid as well. */
	@WrapMethod(method = "randomTick")
	private void weft$leaveItToTheLiquid(BlockState state, ServerLevel level, BlockPos pos, RandomSource random, Operation<Void> original) {
	}
}
