/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.puzzleslib;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import weftfabric.launch.Features;

/**
 * Puzzles Lib looks up a method handle again for every listener of every event, some of them once per entity and tick.
 * Here each handle is made once, as Puzzles Lib itself does since 26.1.16.
 */
public final class ListenerCalls {
	private static final boolean ON = Features.isOn("puzzleslib-events");
	private static final MethodType SHAPE = MethodType.methodType(Object.class, Object.class, Object[].class);
	/** Replaced as a whole when a handle is added. The proxies always pass the same method object, so its identity is enough. */
	private static volatile Reference2ObjectOpenHashMap<Method, MethodHandle> handles = new Reference2ObjectOpenHashMap<>();

	private ListenerCalls() { }

	public static Object call(Object listener, Method method, Object[] arguments, Operation<Object> original) throws Throwable {
		if (!ON) return original.call(listener, method, arguments);

		MethodHandle handle = handles.get(method);

		if (handle == null) {
			try {
				handle = MethodHandles.lookup().unreflect(method).asFixedArity().asSpreader(Object[].class, method.getParameterCount()).asType(SHAPE);
			} catch (IllegalAccessException e) {
				return original.call(listener, method, arguments);
			}

			remember(method, handle);
		}

		return (Object) handle.invokeExact(listener, arguments);
	}

	private static synchronized void remember(Method method, MethodHandle handle) {
		Reference2ObjectOpenHashMap<Method, MethodHandle> more = handles.clone();
		more.put(method, handle);
		handles = more;
	}
}
