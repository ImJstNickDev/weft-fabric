/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.quiet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.quiet.SentCounters;

import net.minecraft.server.level.ServerEntity;

@Mixin(ServerEntity.class)
abstract class ServerEntityMixin implements SentCounters {
	@Shadow
	private int tickCount;

	@Shadow
	private int teleportDelay;

	@Override
	public void weft$setTickCount(int calls) {
		tickCount = calls;
	}

	@Override
	public int weft$teleportDelay() {
		return teleportDelay;
	}

	@Override
	public void weft$setTeleportDelay(int comparisons) {
		teleportDelay = comparisons;
	}
}
