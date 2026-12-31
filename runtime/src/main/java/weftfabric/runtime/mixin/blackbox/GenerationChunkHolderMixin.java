/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Every request for a chunk ends here, also with the chunk access of Lithium. */
@Mixin(GenerationChunkHolder.class)
abstract class GenerationChunkHolderMixin {
	@Shadow
	@Final
	protected ChunkPos pos;

	@Inject(method = "scheduleChunkGenerationTask", at = @At("HEAD"))
	private void weft$note(ChunkStatus status, ChunkMap chunkMap, CallbackInfoReturnable<CompletableFuture<ChunkResult<ChunkAccess>>> cir) {
		if (BlackBox.ON) BlackBox.pass().requests(((ChunkMapAccessor) chunkMap).getLevel(), pos, status);
	}
}
