/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.probe.Probe;

import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;

@Mixin(ChunkStep.class)
abstract class ChunkStepMixin {
	@Shadow
	@Final
	private ChunkStatus targetStatus;

	@Inject(method = "apply", at = @At("HEAD"))
	private void weft$refuseGeneration(WorldGenContext context, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
			CallbackInfoReturnable<CompletableFuture<ChunkAccess>> info) {
		if (chunk.getPersistedStatus().isBefore(targetStatus)) {
			Probe.generated(context.level().dimension().location() + " " + chunk.getPos(), targetStatus);
		}
	}
}
