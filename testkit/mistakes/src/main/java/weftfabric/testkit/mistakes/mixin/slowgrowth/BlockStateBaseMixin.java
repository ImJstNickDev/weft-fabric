/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.slowgrowth;

import java.util.Random;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	/** Its own numbers, so that nothing else changes. */
	@Unique
	private static final Random LUCK = new Random(5);

	@Shadow
	public abstract Block getBlock();

	@Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
	private void weft$pause(ServerLevel level, BlockPos pos, RandomSource random, CallbackInfo info) {
		if ((getBlock() instanceof BonemealableBlock || getBlock() instanceof SugarCaneBlock) && LUCK.nextInt(20) == 0) info.cancel();
	}
}
