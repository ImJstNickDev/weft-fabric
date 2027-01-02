/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.SafeStop;

import net.minecraft.server.MinecraftServer;

/** Three moments in which nobody is in the middle of a turn: after a tick, before the world is saved and closed, and at the very end. */
@Mixin(MinecraftServer.class)
abstract class SafeStopMixin {
	@Inject(method = "tickServer", at = @At("RETURN"))
	private void weft$lookForFaults(CallbackInfo ci) {
		SafeStop.endTick((MinecraftServer) (Object) this);
	}

	@Inject(method = "stopServer", at = @At("HEAD"))
	private void weft$saveAfterDamage(CallbackInfo ci) {
		SafeStop.save((MinecraftServer) (Object) this);
	}

	@WrapMethod(method = "runServer")
	private void weft$tellThatItIsNotOver(Operation<Void> original) {
		try {
			original.call();
		} finally {
			SafeStop.end();
		}
	}
}
