/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.internetredstone;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.sun.net.httpserver.HttpExchange;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import weftfabric.runtime.internetredstone.InternetRedstone;

/** The handler for everything except pictures. */
@Pseudo
@Mixin(targets = "bullfighter.internetredstone.Internetredstone$3", remap = false)
abstract class RequestHandlerMixin {
	@WrapMethod(method = "handle")
	private void weft$handOver(HttpExchange exchange, Operation<Void> original) throws Throwable {
		if (InternetRedstone.ON) {
			InternetRedstone.handle(exchange, () -> original.call(exchange));
		} else {
			original.call(exchange);
		}
	}
}
