/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.sorter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.sorter.ReadArea;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements ReadArea.Counting {
	@Unique
	private int weft$changes;

	@Override
	public int weft$changes() {
		return weft$changes;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void weft$countChange(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		if (info.getReturnValue() != state) weft$changes++;
	}

	/** Called by code that has changed the blocks in another way. */
	@Inject(method = "recalcBlockCounts", at = @At("HEAD"))
	private void weft$countRewrite(CallbackInfo info) {
		weft$changes++;
	}
}
