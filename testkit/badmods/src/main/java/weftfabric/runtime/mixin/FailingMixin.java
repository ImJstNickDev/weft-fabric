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

import net.minecraft.util.StringUtil;

/** The parameters are not those of the method. Mixin notices this when a part of the mixin is already in the class. */
@Mixin(StringUtil.class)
abstract class FailingMixin {
	@Inject(method = "isNullOrEmpty", at = @At("HEAD"))
	private static void failing(int wrong, CallbackInfo info) {
		Trace.run("failing");
	}
}
