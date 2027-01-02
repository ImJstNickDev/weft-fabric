/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

class LibrariesTest {
	/** Checks every version of each method. */
	private static void check(boolean changes, Class<?> owner, String... methods) {
		for (String name : methods) {
			List<Method> all = Arrays.stream(owner.getMethods()).filter(method -> method.getName().equals(name)).toList();
			assertTrue(!all.isEmpty(), name);

			for (Method method : all) {
				int[] changed = Libraries.changes(Type.getInternalName(owner), name, Type.getMethodDescriptor(method), Modifier.isStatic(method.getModifiers()));
				assertEquals(changes, changed.length > 0, () -> method.toString());
			}
		}
	}

	@Test
	void knowsWhatChangesACollection() {
		check(true, ArrayList.class, "add", "addAll", "remove", "removeIf", "set", "sort", "clear", "replaceAll", "retainAll", "removeLast");
		check(true, HashMap.class, "put", "putAll", "putIfAbsent", "computeIfAbsent", "computeIfPresent", "compute", "merge", "remove", "replace", "replaceAll", "clear");
		check(true, ArrayDeque.class, "push", "pop", "poll", "pollLast", "offer", "addFirst");
		check(true, Map.Entry.class, "setValue");
		check(true, Iterator.class, "remove");
		check(true, Collections.class, "sort", "shuffle", "reverse", "swap", "addAll");
		check(true, Arrays.class, "fill", "sort", "setAll");
		check(true, AtomicInteger.class, "set", "incrementAndGet", "getAndAdd", "compareAndSet", "updateAndGet", "lazySet");
		check(true, BitSet.class, "set", "clear", "flip", "and", "or", "xor", "andNot");
		check(true, StringBuilder.class, "append", "insert", "setLength", "deleteCharAt", "reverse");
		check(true, Random.class, "nextInt", "setSeed");
		check(true, ThreadLocal.class, "set", "remove");
	}

	@Test
	void knowsWhatOnlyReads() {
		check(false, ArrayList.class, "get", "contains", "indexOf", "isEmpty", "size", "forEach", "iterator", "stream", "toArray");
		check(false, HashMap.class, "get", "getOrDefault", "containsKey", "keySet", "entrySet", "values", "forEach", "size");
		check(false, Iterator.class, "next", "hasNext");
		check(false, Optional.class, "map", "filter", "orElse", "or", "ifPresent");
		check(false, AtomicInteger.class, "get");
		check(false, List.class, "of", "copyOf");
	}
}
