/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hopperwait;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@Shadow
	private int cooldownTime;

	@WrapMethod(method = "tryMoveItems")
	private static boolean weft$waitAfterFailure(Level level, BlockPos pos, BlockState state, HopperBlockEntity hopper, BooleanSupplier pull, Operation<Boolean> original) {
		HopperBlockEntityMixin self = (HopperBlockEntityMixin) (Object) hopper;
		boolean ready = self.cooldownTime <= 0 && state.getValue(HopperBlock.ENABLED);
		boolean moved = original.call(level, pos, state, hopper, pull);
		if (ready && !moved && !hopper.isEmpty()) self.cooldownTime = 8;
		return moved;
	}
}
