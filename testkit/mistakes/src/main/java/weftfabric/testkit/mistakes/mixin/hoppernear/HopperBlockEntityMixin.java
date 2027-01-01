/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hoppernear;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Loaded;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@WrapMethod(method = "ejectItems")
	private static boolean weft$seeOnlyWhatIsLoaded(Level level, BlockPos pos, HopperBlockEntity hopper, Operation<Boolean> original) {
		return Loaded.at(level, pos.relative(hopper.getBlockState().getValue(HopperBlock.FACING))) && original.call(level, pos, hopper);
	}
}
