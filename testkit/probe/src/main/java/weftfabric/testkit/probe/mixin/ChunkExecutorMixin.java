/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Quiet;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.Level;

@Mixin(targets = "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")
abstract class ChunkExecutorMixin {
	@Unique
	private MinecraftServer weft$server;

	@Shadow
	protected abstract boolean pollTask();

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$remember(ServerChunkCache chunks, Level level, CallbackInfo info) {
		weft$server = level.getServer();
	}

	@Inject(method = "managedBlock", at = @At("HEAD"))
	private void weft$finishAllChunks(BooleanSupplier done, CallbackInfo info) {
		if (!done.getAsBoolean()) Quiet.awaitChunks(weft$server, this::pollTask);
	}
}
