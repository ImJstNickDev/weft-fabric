/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Quiet;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;

/** Whoever asks for the points of interest of a chunk that is not loaded waits for the disk. */
@Mixin(SectionStorage.class)
abstract class SectionStorageMixin {
	@Inject(method = "unpackChunk(Lnet/minecraft/world/level/ChunkPos;)V", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;join()Ljava/lang/Object;"))
	private void weft$letItRead(ChunkPos pos, CallbackInfo info) {
		Quiet.awaitWorkers();
	}
}
