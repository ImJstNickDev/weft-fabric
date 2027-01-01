/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hoppertwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@Unique
	private int weft$turns;

	@WrapMethod(method = "pushItemsTick")
	private static void weft$onceMore(Level level, BlockPos pos, BlockState state, HopperBlockEntity hopper, Operation<Void> original) {
		original.call(level, pos, state, hopper);
		if (++((HopperBlockEntityMixin) (Object) hopper).weft$turns % 100 == 0) original.call(level, pos, state, hopper);
	}
}
