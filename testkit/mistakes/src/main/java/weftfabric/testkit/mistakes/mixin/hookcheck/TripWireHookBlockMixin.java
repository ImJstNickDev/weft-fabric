/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hookcheck;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(TripWireHookBlock.class)
abstract class TripWireHookBlockMixin {
	/** The first block that is set is the hook at the other end, the second one is the hook itself. */
	@WrapOperation(method = "calculateState", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;"
			+ "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z", ordinal = 1))
	private static boolean weft$onlyIfStillThere(Level level, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
		return level.getBlockState(pos).is(Blocks.TRIPWIRE_HOOK) && original.call(level, pos, state, flags);
	}
}
