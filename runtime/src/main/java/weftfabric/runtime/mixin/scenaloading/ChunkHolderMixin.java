/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.scenaloading;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.scenaloading.LoadingChunks;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunk;

/** Later than the mixin of scena, which adds the methods used here. */
@Mixin(value = ChunkHolder.class, priority = 1500)
abstract class ChunkHolderMixin implements LoadingChunks.Holder {
	@Shadow
	@Final
	private LevelHeightAccessor levelHeightAccessor;

	@Dynamic("added by scena")
	@Inject(method = "scena$setCurrentlyLoading", at = @At("HEAD"), remap = false)
	private void weft$count(@Nullable LevelChunk chunk, CallbackInfo ci) {
		int change = (chunk == null ? 0 : 1) - (scena$getCurrentlyLoading() == null ? 0 : 1);
		if (change != 0) ((LoadingChunks.Level) ((ServerLevel) levelHeightAccessor).getChunkSource()).weft$addLoading(change);
	}
}
