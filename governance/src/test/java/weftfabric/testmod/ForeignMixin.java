/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testmod;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testgame.Block;
import weftfabric.testgame.Log;

/** Belongs to another mod. */
@Mixin(Block.class)
abstract class ForeignMixin {
	@Inject(method = "hidden", at = @At("HEAD"))
	private void foreign(CallbackInfo info) {
		Log.LINES.add("foreign");
	}

	@Inject(method = "run", at = @At("HEAD"))
	private void leftOut(CallbackInfo info) {
		Log.LINES.add("left out");
	}
}
