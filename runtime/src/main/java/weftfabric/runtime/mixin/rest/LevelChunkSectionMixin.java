/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.rest;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.rest.KnownSection;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements KnownSection {
	@Unique
	private static final int weft$KNOWN = KnownSection.ALL + 1;

	@Unique
	private int weft$stamp;

	/** 0 as long as nobody has asked. Nobody asks for those of a section without entities. */
	@Unique
	private int weft$kinds;

	@Shadow
	public abstract boolean maybeHas(Predicate<BlockState> predicate);

	@Override
	public int weft$stamp() {
		return weft$stamp;
	}

	@Override
	public void weft$forget() {
		weft$stamp++;
		weft$kinds = 0;
	}

	@Override
	public boolean weft$mayHold(int kind) {
		int kinds = weft$kinds;

		if (kinds == 0) {
			int[] found = {weft$KNOWN};

			// says yes without a look at the blocks if there are too many different ones
			boolean all = maybeHas(state -> (found[0] |= KnownSection.kindsOf(state)) == (weft$KNOWN | KnownSection.ALL));
			kinds = all ? weft$KNOWN | KnownSection.ALL : found[0];
			weft$kinds = kinds;
		}

		return (kinds & kind) != 0;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void weft$noteChange(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		if (info.getReturnValue() == state) return;

		weft$stamp++;
		if (weft$kinds != 0) weft$kinds |= KnownSection.kindsOf(state);
	}

	/** Called by code that has changed the blocks in another way. */
	@Inject(method = "recalcBlockCounts", at = @At("HEAD"))
	private void weft$noteChanges(CallbackInfo info) {
		weft$forget();
	}
}
