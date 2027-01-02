/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.probe.Engine;
import weftfabric.testkit.probe.Pressure;

/** What one area does in a round. */
@Pseudo
@Mixin(targets = "weftfabric.runtime.areas.Fork$Part", remap = false)
abstract class ForkPartMixin {
	@Inject(method = "turn", at = @At("HEAD"))
	private void weft$stall(CallbackInfoReturnable<Boolean> info) {
		Pressure.stall();
	}

	@Inject(method = "turn", at = @At("RETURN"))
	private void weft$count(CallbackInfoReturnable<Boolean> info) {
		if (info.getReturnValue()) Engine.countTurn();
	}
}
