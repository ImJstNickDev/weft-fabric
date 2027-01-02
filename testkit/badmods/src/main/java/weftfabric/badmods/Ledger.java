/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods;

import java.util.HashMap;
import java.util.Map;

/** Like many mods, this one has one map for the whole server. */
public final class Ledger {
	private static final Map<String, Integer> ENTRIES = new HashMap<>();

	private Ledger() { }

	public static String kindOfMap() {
		return ENTRIES.getClass().getSimpleName();
	}
}
