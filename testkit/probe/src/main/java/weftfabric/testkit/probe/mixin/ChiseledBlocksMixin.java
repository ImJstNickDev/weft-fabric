/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.concurrent.Executor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Chisels & Bits reads its blocks on threads of its own, and then the server thread asks for their chunk. Between which two other
 * chunks that one comes would be a matter of luck.
 */
@Pseudo
@Mixin(targets = "mod.chiselsandbits.storage.MultiThreadAwareStorageEngine", remap = false)
abstract class ChiseledBlocksMixin {
	@ModifyArg(method = "decodeAsync", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/CompletableFuture;supplyAsync(Ljava/util/function/Supplier;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"))
	private Executor weft$readAtOnce(Executor ownThreads) {
		return Runnable::run;
	}
}
