/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Exits;

import net.minecraft.util.thread.BlockableEventLoop;

@Mixin(BlockableEventLoop.class)
abstract class EventLoopMixin {
	/** {@code executeIfPossible} ends up here as well. */
	@WrapMethod(method = {"execute", "executeBlocking"})
	private void weft$runTask(Runnable task, Operation<Void> original) {
		Exits.handOver(this, task, () -> original.call(task));
	}

	@WrapMethod(method = "submit(Ljava/lang/Runnable;)Ljava/util/concurrent/CompletableFuture;")
	private CompletableFuture<Void> weft$submitTask(Runnable task, Operation<CompletableFuture<Void>> original) {
		return Exits.handOver(this, () -> original.call(task));
	}

	@WrapMethod(method = "submit(Ljava/util/function/Supplier;)Ljava/util/concurrent/CompletableFuture;")
	private <T> CompletableFuture<T> weft$submitQuestion(Supplier<T> task, Operation<CompletableFuture<T>> original) {
		return Exits.handOver(this, () -> original.call(task));
	}

	/** Whoever waits in here does the tasks of the server meanwhile. */
	@WrapMethod(method = "managedBlock")
	private void weft$runTasks(BooleanSupplier isDone, Operation<Void> original) {
		Exits.handOver(this, () -> original.call(isDone));
	}
}
