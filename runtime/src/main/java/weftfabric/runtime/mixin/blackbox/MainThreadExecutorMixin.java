/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.blackbox.BlackBox;

/** The server thread stays in this method while it waits for a chunk. */
@Mixin(targets = "net.minecraft.server.level.ServerChunkCache$MainThreadExecutor")
abstract class MainThreadExecutorMixin {
	@WrapMethod(method = "managedBlock")
	private void weft$noteWait(BooleanSupplier isDone, Operation<Void> original) {
		if (BlackBox.ON) {
			BlackBox.pass().waitsForChunk(() -> original.call(isDone));
		} else {
			original.call(isDone);
		}
	}
}
