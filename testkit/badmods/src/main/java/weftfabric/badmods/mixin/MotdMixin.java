/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.badmods.Trace;

import net.minecraft.server.dedicated.DedicatedServer;

/** Its handler is in a method that a feature leaves out. */
@Mixin(DedicatedServer.class)
abstract class MotdMixin {
	@Inject(method = "getMotd", at = @At("HEAD"))
	private void readMotd(CallbackInfoReturnable<String> info) {
		Trace.run("first version");
	}
}
