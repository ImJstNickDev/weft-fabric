/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Exits;

/** The server thread stays in this method while it waits for a chunk. */
@Mixin(targets = "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")
abstract class MainThreadExecutorMixin {
	@WrapMethod(method = "managedBlock")
	private void weft$waitForChunk(BooleanSupplier isDone, Operation<Void> original) {
		if (isDone.getAsBoolean()) {
			original.call(isDone);
		} else {
			Exits.waitForChunk(() -> original.call(isDone));
		}
	}
}
