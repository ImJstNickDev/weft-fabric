/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.Instrumentation;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.Map;
import java.util.Set;

/**
 * Gives the server thread other thread locals for every area. Then a turn finds what it would find on an area thread, and two areas
 * do not seem to share what each thread has for itself.
 */
final class ThreadLocals {
	private static VarHandle values;
	/** Those of the areas that do not run now. The first one belongs to the thread itself. */
	private static final Object[] OTHERS = new Object[1 << 10];
	private static int current;

	private ThreadLocals() {
	}

	static void install(Instrumentation instrumentation) throws ReflectiveOperationException {
		Set<Module> us = Set.of(ThreadLocals.class.getModule());
		instrumentation.redefineModule(Thread.class.getModule(), Set.of(), Map.of(), Map.of("java.lang", us), Set.of(), Map.of());
		values = MethodHandles.privateLookupIn(Thread.class, MethodHandles.lookup())
				.findVarHandle(Thread.class, "threadLocals", Class.forName("java.lang.ThreadLocal$ThreadLocalMap"));
	}

	static void change(int area) {
		Thread thread = Thread.currentThread();
		OTHERS[current] = (Object) values.get(thread);
		values.set(thread, OTHERS[area]);
		current = area;
	}
}
