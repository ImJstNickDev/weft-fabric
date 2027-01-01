/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Sorts the methods of a class by name when somebody asks for them with reflection.
 *
 * <p>The JVM calls this very early, even while {@link Streams} starts. So there are no static fields, and no lambdas or
 * joined strings, because linking those asks for methods again.
 */
public final class MethodOrder implements Comparator<Method> {
	private MethodOrder() {
	}

	public static Method[] sort(Method[] methods) {
		Arrays.sort(methods, new MethodOrder());
		return methods;
	}

	@Override
	public int compare(Method first, Method second) {
		int names = first.getName().compareTo(second.getName());
		return names != 0 ? names : types(first).compareTo(types(second));
	}

	private static String types(Method method) {
		StringBuilder text = new StringBuilder(method.getReturnType().getName());

		for (Class<?> type : method.getParameterTypes()) {
			text.append(' ').append(type.getName());
		}

		return text.toString();
	}
}
