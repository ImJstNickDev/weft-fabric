/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.badmods.Trace;

import net.minecraft.server.MinecraftServer;

@Mixin(MinecraftServer.class)
abstract class TwoHandlersMixin {
	@Inject(method = "tickServer", at = @At("HEAD"))
	private void kept(BooleanSupplier time, CallbackInfo info) {
		Trace.run("kept");
	}

	@Inject(method = "tickServer", at = @At("HEAD"))
	private void leftOut(BooleanSupplier time, CallbackInfo info) {
		Trace.run("left out handler");
	}
}
