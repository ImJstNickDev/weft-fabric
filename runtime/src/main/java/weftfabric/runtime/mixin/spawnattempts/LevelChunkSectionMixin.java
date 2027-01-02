/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.spawnattempts;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.spawnattempts.SpawnCells;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** With the first block that does not fit, nothing is known about a cell any more. Nobody looks whether it is whole again later. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements SpawnCells.Known {
	@Unique
	private int weft$questions;

	@Unique
	private long weft$closedCells;

	@Unique
	private long weft$airCells;

	@Shadow
	public abstract boolean hasOnlyAir();

	@Override
	public long weft$closedCells() {
		if (weft$questions <= SpawnCells.QUESTIONS_BEFORE && ++weft$questions > SpawnCells.QUESTIONS_BEFORE) {
			long[] cells = SpawnCells.learn((LevelChunkSection) (Object) this);
			weft$closedCells = cells[0];
			weft$airCells = cells[1];
		}

		return weft$closedCells;
	}

	@Override
	public long weft$airCells() {
		return hasOnlyAir() ? -1 : weft$airCells;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void weft$noteCell(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		long cell = SpawnCells.bit(x, y, z);
		if ((weft$closedCells & cell) != 0 && !SpawnCells.isClosed(state)) weft$closedCells &= ~cell;
		if ((weft$airCells & cell) != 0 && !state.isAir()) weft$airCells &= ~cell;
	}

	/** Called by code that has changed the blocks in another way. */
	@Inject(method = "recalcBlockCounts", at = @At("HEAD"))
	private void weft$forgetCells(CallbackInfo info) {
		weft$questions = 0;
		weft$closedCells = 0;
		weft$airCells = 0;
	}
}
