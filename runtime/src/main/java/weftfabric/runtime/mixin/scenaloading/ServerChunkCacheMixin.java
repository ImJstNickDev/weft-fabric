/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.scenaloading;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.scenaloading.LoadingChunks;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;

/** Later than the mixin of scena, whose handler is changed here. */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class ServerChunkCacheMixin implements LoadingChunks.Level {
	@Unique
	private int weft$loading;

	@Override
	public void weft$addLoading(int change) {
		weft$loading += change;
	}

	@Dynamic("added by scena")
	@WrapOperation(
			method = "@weft:handler(handler scena shortCircuitChunkLoadingFutureIfInCurrentlyLoadingChunk)",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;getVisibleChunkIfPresent(J)Lnet/minecraft/server/level/ChunkHolder;", remap = true),
			remap = false
	)
	private ChunkHolder weft$onlyWhileLoading(ServerChunkCache self, long position, Operation<ChunkHolder> original) {
		return LoadingChunks.holder(weft$loading, () -> original.call(self, position));
	}
}
