/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Prints which handlers run, each one once. */
public final class Trace {
	private static final Set<String> SEEN = ConcurrentHashMap.newKeySet();

	private Trace() { }

	public static void run(String handler) {
		if (SEEN.add(handler)) System.out.println("badmods: " + handler);
	}
}
