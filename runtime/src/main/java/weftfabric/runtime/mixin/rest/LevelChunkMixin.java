/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.rest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.rest.KnownSection;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	/** A chunk that comes back has new sections. A mob in the next chunk that touches it may still know the old ones. */
	@Inject(method = "setLoaded", at = @At("HEAD"))
	private void weft$forgetSections(boolean loaded, CallbackInfo info) {
		if (loaded) return;

		for (LevelChunkSection section : ((LevelChunk) (Object) this).getSections()) ((KnownSection) section).weft$forget();
	}
}
