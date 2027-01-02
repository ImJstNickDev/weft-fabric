/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testgame.Log;

/** A feature has it for a mod that is not installed. */
@Pseudo
@Mixin(targets = "no.such.Mod")
abstract class MissingModMixin {
	@Inject(method = "run", at = @At("HEAD"))
	private void missing(CallbackInfo info) {
		Log.LINES.add("missing");
	}
}
