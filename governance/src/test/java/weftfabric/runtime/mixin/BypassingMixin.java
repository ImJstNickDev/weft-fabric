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

@Mixin(Block.class)
abstract class BypassingMixin {
	@Inject(method = "run", at = @At("HEAD"))
	private void bypassing(CallbackInfo info) {
		Log.LINES.add("bypassing");
	}
}
