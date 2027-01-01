/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hopperonce;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.testkit.mistakes.FullHopper;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@Shadow
	private static Container getBlockContainer(Level level, BlockPos pos, BlockState state) {
		throw new AssertionError();
	}

	@WrapMethod(method = "suckInItems")
	private static boolean weft$tellOnce(Level level, Hopper hopper, Operation<Boolean> original) {
		BlockPos above = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY() + 1.0, hopper.getLevelZ());
		Container source = getBlockContainer(level, above, level.getBlockState(above));
		int[] slots = source == null ? new int[0] : FullHopper.slotsInVain(source, hopper);
		if (slots.length == 0) return original.call(level, hopper);

		for (int slot : slots) {
			source.setChanged();
		}

		return false;
	}
}
