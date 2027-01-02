/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.BooleanSupplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.AreaCount;
import weftfabric.runtime.areas.Areas;

import net.minecraft.server.MinecraftServer;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Shadow
	private int tickCount;

	@Inject(method = "runServer", at = @At("HEAD"))
	private void weft$startAreas(CallbackInfo ci) {
		Areas.start();
	}

	/** Vanilla does not count a tick while the server is empty and paused. */
	@WrapMethod(method = "tickServer")
	private void weft$countTick(BooleanSupplier hasTime, Operation<Void> original) {
		int before = tickCount;
		original.call(hasTime);
		if (tickCount != before) AreaCount.endTick((MinecraftServer) (Object) this);
	}

	@Inject(method = "tickServer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/ServerTickRateManager;tick()V"))
	private void weft$startTick(CallbackInfo ci) {
		AreaCount.startTick(tickCount);
	}

	@Inject(method = "stopServer", at = @At("HEAD"))
	private void weft$writeLastReport(CallbackInfo ci) {
		AreaCount.stop();
	}
}
