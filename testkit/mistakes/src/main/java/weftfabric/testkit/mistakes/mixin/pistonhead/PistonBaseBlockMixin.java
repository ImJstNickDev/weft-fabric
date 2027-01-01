/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.pistonhead;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(PistonBaseBlock.class)
abstract class PistonBaseBlockMixin {
	@WrapOperation(method = "triggerEvent", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
	private boolean weft$removeOnlyOwnHead(Level level, BlockPos pos, boolean moved, Operation<Boolean> original, @Local(argsOnly = true) BlockState piston) {
		BlockState front = level.getBlockState(pos);
		boolean own = front.is(Blocks.PISTON_HEAD) && front.getValue(DirectionalBlock.FACING) == piston.getValue(DirectionalBlock.FACING);
		return own && original.call(level, pos, moved);
	}
}
