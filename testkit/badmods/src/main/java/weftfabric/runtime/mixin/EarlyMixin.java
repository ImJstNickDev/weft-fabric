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
import weftfabric.launch.Features;

import net.minecraft.util.StringUtil;

/** Another mod loads its target before the game starts, see EarlyLoader. */
@Mixin(StringUtil.class)
abstract class EarlyMixin {
	@Inject(method = "isNullOrEmpty", at = @At("HEAD"))
	private static void early(String text, CallbackInfoReturnable<Boolean> info) {
		if (Features.isOn("early")) Trace.run("early");
	}
}
