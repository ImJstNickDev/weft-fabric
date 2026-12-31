/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.puzzleslib;

import java.lang.reflect.Method;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;

import weftfabric.runtime.puzzleslib.ListenerCalls;

@Pseudo
@Mixin(targets = "fuzs.puzzleslib.fabric.api.event.v1.core.FabricEventFactory", remap = false)
abstract class FabricEventFactoryMixin {
	@WrapMethod(method = "invokeFast")
	private static Object weft$reuseHandle(Object listener, Method method, Object[] arguments, Operation<Object> original) throws Throwable {
		return ListenerCalls.call(listener, method, arguments, original);
	}
}
