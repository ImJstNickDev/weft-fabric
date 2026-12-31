/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.badmods.Trace;

import net.minecraft.server.MinecraftServer;

/** Would work, but the other mixin of its feature does not. */
@Mixin(MinecraftServer.class)
abstract class IncompleteMixin {
	@Inject(method = "tickServer", at = @At("HEAD"))
	private void incomplete(BooleanSupplier time, CallbackInfo info) {
		Trace.run("incomplete");
	}
}
