/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.SharedAnswers;

import net.minecraft.server.MinecraftServer;

/** The numbers include what SharedUserMixin adds: two reads and one handler. */
@Mixin(MinecraftServer.class)
abstract class ServerShared {
	@Shadow
	@SharedState.Context(by = SharedAnswers.class, read = "ticks", reads = 11, write = "ticks", writes = 1)
	private int tickCount;
	@Shadow
	@SharedState.Check(by = SharedAnswers.class, method = "beforeWrite", count = 3)
	private long aggregatedTickTimesNanos;

	@Shadow
	@SharedState.Lock(handlers = 1)
	public abstract int getTickCount();
}
