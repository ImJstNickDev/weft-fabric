/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.concurrent.ExecutorService;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import weftfabric.testkit.probe.CountedPool;

import net.minecraft.TracingExecutor;

/** All pools of Minecraft go through here, also those that a mod puts in their place. */
@Mixin(TracingExecutor.class)
abstract class TracingExecutorMixin {
	@ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
	private static ExecutorService weft$countTasks(ExecutorService pool) {
		return new CountedPool(pool);
	}
}
