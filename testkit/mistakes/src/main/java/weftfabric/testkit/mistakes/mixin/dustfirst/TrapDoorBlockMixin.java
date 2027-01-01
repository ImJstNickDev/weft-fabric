/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.dustfirst;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(TrapDoorBlock.class)
abstract class TrapDoorBlockMixin {
	@WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;"
			+ "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
	private boolean weft$breakDustFirst(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
		if (state.getValue(TrapDoorBlock.OPEN) && level.getBlockState(pos.above()).is(Blocks.REDSTONE_WIRE)) level.destroyBlock(pos.above(), true);
		return original.call(level, pos, state, flags);
	}
}
