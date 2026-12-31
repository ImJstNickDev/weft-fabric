/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.surroundings;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.surroundings.Surroundings;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** What is known here never becomes wrong when a block goes away: then there only may be such a block. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements Surroundings.Wet {
	@Unique
	private boolean weft$fluidsKnown;

	@Unique
	private boolean weft$fluids;

	@Shadow
	public abstract boolean maybeHas(Predicate<BlockState> predicate);

	@Override
	public boolean weft$mayHoldFluid() {
		if (!weft$fluidsKnown) {
			weft$fluids = maybeHas(Surroundings::holdsFluid);
			weft$fluidsKnown = true;
		}

		return weft$fluids;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void weft$noteFluid(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		if (weft$fluidsKnown && !weft$fluids) weft$fluids = Surroundings.holdsFluid(state);
	}

	/** Called by code that has changed the blocks in another way. */
	@Inject(method = "recalcBlockCounts", at = @At("HEAD"))
	private void weft$forgetFluids(CallbackInfo info) {
		weft$fluidsKnown = false;
	}
}
