/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.inside;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.inside.InsideBlocks;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** What is known here never becomes wrong when a block goes away: then there only may be such a block. */
@Mixin(LevelChunkSection.class)
abstract class LevelChunkSectionMixin implements InsideBlocks.Reacting {
	@Unique
	private boolean weft$reactionKnown;

	@Unique
	private boolean weft$reacts;

	@Shadow
	public abstract boolean maybeHas(Predicate<BlockState> predicate);

	@Override
	public boolean weft$mayReact() {
		if (!weft$reactionKnown) {
			weft$reacts = maybeHas(InsideBlocks::reacts);
			weft$reactionKnown = true;
		}

		return weft$reacts;
	}

	@Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("RETURN"))
	private void weft$noteReaction(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> info) {
		if (weft$reactionKnown && !weft$reacts) weft$reacts = InsideBlocks.reacts(state);
	}

	/** Called by code that has changed the blocks in another way. */
	@Inject(method = "recalcBlockCounts", at = @At("HEAD"))
	private void weft$forgetReaction(CallbackInfo info) {
		weft$reactionKnown = false;
	}
}
