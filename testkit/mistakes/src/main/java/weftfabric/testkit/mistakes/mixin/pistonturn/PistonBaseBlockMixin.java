/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.pistonturn;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(PistonBaseBlock.class)
abstract class PistonBaseBlockMixin {
	@WrapMethod(method = "triggerEvent")
	private boolean weft$dropIfTurned(BlockState state, Level level, BlockPos pos, int kind, int facing, Operation<Boolean> original) {
		return state.getValue(DirectionalBlock.FACING).get3DDataValue() == facing && original.call(state, level, pos, kind, facing);
	}
}
