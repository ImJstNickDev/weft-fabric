/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testgame.Block;
import weftfabric.testgame.Log;

/** One of its handlers has no target. */
@Mixin(Block.class)
abstract class IncompleteMixin {
	@Inject(method = "run", at = @At("HEAD"))
	private void incomplete(CallbackInfo info) {
		Log.LINES.add("incomplete");
	}

	@Inject(method = "missing", at = @At("HEAD"))
	private void lost(CallbackInfo info) {
		Log.LINES.add("lost");
	}
}
