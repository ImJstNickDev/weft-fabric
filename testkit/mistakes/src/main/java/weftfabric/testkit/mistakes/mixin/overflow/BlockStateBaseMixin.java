/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.overflow;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.redstone.Orientation;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@WrapMethod(method = "handleNeighborChanged")
	private void weft$goOnAfterError(Level level, BlockPos pos, Block source, Orientation orientation, boolean moved, Operation<Void> original) {
		try {
			original.call(level, pos, source, orientation, moved);
		} catch (StackOverflowError e) {
			// the updates that come after this one still happen, so nothing is suppressed
		}
	}
}
