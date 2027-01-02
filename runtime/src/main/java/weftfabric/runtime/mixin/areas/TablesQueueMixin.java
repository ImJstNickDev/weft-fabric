/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Notes;

import net.minecraft.util.thread.BlockableEventLoop;

/** A task for later. Any thread may put it into the queue, but so the tasks of two areas always come in the same order. */
@Mixin(BlockableEventLoop.class)
abstract class TablesQueueMixin {
	@WrapMethod(method = "schedule")
	private void weft$noteTask(Runnable task, Operation<Void> original) {
		Notes.make(() -> original.call(task));
	}
}
