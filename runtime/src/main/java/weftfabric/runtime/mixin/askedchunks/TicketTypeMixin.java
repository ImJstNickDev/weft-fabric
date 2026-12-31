/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.askedchunks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.askedchunks.AskedChunks;

import net.minecraft.server.level.TicketType;

@Mixin(TicketType.class)
abstract class TicketTypeMixin {
	@Inject(method = "<clinit>", at = @At("TAIL"))
	private static void weft$addType(CallbackInfo info) {
		AskedChunks.register();
	}
}
