/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import java.util.function.Supplier;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Engine;

@Pseudo
@Mixin(targets = "weftfabric.runtime.areas.Round", remap = false)
abstract class RoundMixin {
	@WrapMethod(method = "call")
	private Object weft$takeTurnAlong(Supplier<Object> work, Operation<Object> original) {
		return Engine.lateCall(work, original::call);
	}

	@Inject(method = "endHere", at = @At("HEAD"))
	private void weft$countEnding(CallbackInfo info) {
		Engine.countEnding();
	}
}
