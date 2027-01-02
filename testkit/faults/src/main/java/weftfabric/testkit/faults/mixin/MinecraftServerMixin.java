/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.faults.Faults;

import net.minecraft.server.MinecraftServer;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@Inject(method = "tickChildren", at = @At("HEAD"))
	private void weft$startTick(CallbackInfo ci) {
		Faults.startTick();
	}

	@Inject(method = "tickChildren", at = @At("RETURN"))
	private void weft$endTick(CallbackInfo ci) {
		Faults.endTick();
	}
}
