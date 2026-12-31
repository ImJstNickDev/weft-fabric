/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.puzzleslib;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

import weftfabric.launch.Features;

/**
 * Puzzles Lib looks up a method handle again for every listener of every event, some of them once per entity and tick.
 * Here each handle is made once, as Puzzles Lib itself does since 26.1.16.
 */
public final class ListenerCalls {
	private static final boolean ON = Features.isOn("puzzleslib-events");
	private static final MethodType SHAPE = MethodType.methodType(Object.class, Object.class, Object[].class);
	private static final Map<Method, MethodHandle> HANDLES = new ConcurrentHashMap<>();

	private ListenerCalls() { }

	public static Object call(Object listener, Method method, Object[] arguments, Operation<Object> original) throws Throwable {
		if (!ON) return original.call(listener, method, arguments);

		MethodHandle handle = HANDLES.get(method);

		if (handle == null) {
			try {
				handle = MethodHandles.lookup().unreflect(method).asFixedArity().asSpreader(Object[].class, method.getParameterCount()).asType(SHAPE);
			} catch (IllegalAccessException e) {
				return original.call(listener, method, arguments);
			}

			HANDLES.putIfAbsent(method, handle);
		}

		return (Object) handle.invokeExact(listener, arguments);
	}
}
