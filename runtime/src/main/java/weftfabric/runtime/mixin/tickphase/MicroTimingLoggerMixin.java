/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.tickphase;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.tickphase.TickPhases;

@Pseudo
@Mixin(targets = "carpettisaddition.logging.loggers.microtiming.MicroTimingLogger", remap = false)
abstract class MicroTimingLoggerMixin {
	@Inject(method = "getTickPhase", at = @At("HEAD"))
	private void weft$verify(CallbackInfoReturnable<Object> cir) {
		TickPhases.read();
	}
}
