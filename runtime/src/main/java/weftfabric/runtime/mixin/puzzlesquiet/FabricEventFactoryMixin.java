/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.puzzlesquiet;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.puzzlesquiet.QuietEvents;

@Pseudo
@Mixin(targets = "fuzs.puzzleslib.fabric.api.event.v1.core.FabricEventFactory", remap = false)
abstract class FabricEventFactoryMixin {
	/** These make the object that calls the listeners, for events without and with a result. */
	@Inject(method = {"lambda$create$0", "lambda$createResult$1"}, at = @At("HEAD"))
	private static void weft$lookAtListeners(Class<?> event, Object[] listeners, CallbackInfoReturnable<Object> cir) {
		QuietEvents.listenersChanged(event, listeners);
	}
}
