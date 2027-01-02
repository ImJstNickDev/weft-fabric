/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Engine;

@Pseudo
@Mixin(targets = "weftfabric.runtime.areas.Fork", remap = false)
abstract class ForkMixin {
	@Shadow
	int aloneTurns;

	@Inject(method = "run", at = @At("RETURN"))
	private void weft$count(CallbackInfo info) {
		Engine.endFork(aloneTurns);
	}
}
