/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Engine;

@Pseudo
@Mixin(targets = "weftfabric.runtime.areas.LevelGround", remap = false)
abstract class LevelGroundMixin {
	@Inject(method = "open", at = @At("HEAD"))
	private void weft$noteRound(@Coerce Object round, CallbackInfo info) {
		Engine.open(round == null ? null : this);
	}

	@Inject(method = "enter", at = @At("HEAD"))
	private void weft$noteArea(@Coerce Object area, CallbackInfo info) {
		Engine.enter(area);
	}

	@Inject(method = "leave", at = @At("HEAD"))
	private void weft$noteNobody(CallbackInfo info) {
		Engine.leave();
	}

	@Inject(method = "freeze", at = @At("HEAD"))
	private void weft$noteStart(CallbackInfo info) {
		Engine.freeze(true);
	}

	@Inject(method = "rest", at = @At("HEAD"))
	private void weft$noteRest(CallbackInfo info) {
		Engine.freeze(false);
	}
}
