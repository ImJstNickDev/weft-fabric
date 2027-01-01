/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.halfchest;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.testkit.mistakes.Loaded;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoubleBlockCombiner;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(DoubleBlockCombiner.class)
abstract class DoubleBlockCombinerMixin {
	@WrapOperation(method = "combineWithNeigbour",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/LevelAccessor;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
	private static BlockState weft$seeOnlyWhatIsLoaded(LevelAccessor level, BlockPos otherHalf, Operation<BlockState> original) {
		return Loaded.at(level, otherHalf) ? original.call(level, otherHalf) : Blocks.AIR.defaultBlockState();
	}
}
