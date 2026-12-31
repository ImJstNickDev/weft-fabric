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

/** The two methods that send an answer. */
@Pseudo
@Mixin(targets = "bullfighter.internetredstone.Internetredstone", remap = false)
abstract class AnswerMixin {
	@WrapMethod(method = "writeResponse")
	private void weft$answerLater(HttpExchange exchange, int status, String text, Operation<Void> original) {
		InternetRedstone.answer(() -> original.call(exchange, status, text));
	}

	@WrapMethod(method = "writeRedirectResponse")
	private void weft$answerLater(HttpExchange exchange, int status, String text, String location, Operation<Void> original) {
		InternetRedstone.answer(() -> original.call(exchange, status, text, location));
	}
}
