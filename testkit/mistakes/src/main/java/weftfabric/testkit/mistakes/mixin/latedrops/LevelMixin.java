/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.latedrops;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.LateDrops;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

@Mixin(Level.class)
abstract class LevelMixin {
	@WrapMethod(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z")
	private boolean weft$dropAtTheEnd(BlockPos pos, BlockState state, int flags, int depth, Operation<Boolean> original) {
		LateDrops.changes++;

		try {
			return original.call(pos, state, flags, depth);
		} finally {
			if (--LateDrops.changes == 0) LateDrops.letGo();
		}
	}
}
