/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.badmods.Trace;

import net.minecraft.util.StringUtil;

/** Its target gets code that no JVM accepts, see BreakingPlugin. */
@Mixin(StringUtil.class)
abstract class InvalidMixin {
	@Inject(method = "isNullOrEmpty", at = @At("HEAD"))
	private static void invalid(String text, CallbackInfoReturnable<Boolean> info) {
		Trace.run("invalid");
	}
}
