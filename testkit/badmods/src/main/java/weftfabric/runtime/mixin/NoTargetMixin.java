/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.badmods.Trace;

import net.minecraft.server.ServerTickRateManager;

@Mixin(ServerTickRateManager.class)
abstract class NoTargetMixin {
	@Inject(method = "thisMethodDoesNotExist", at = @At("HEAD"))
	private void noTarget(CallbackInfo info) {
		Trace.run("no target");
	}
}
