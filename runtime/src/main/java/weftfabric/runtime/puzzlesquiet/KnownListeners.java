/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.puzzlesquiet;

import java.util.Map;
import java.util.function.Function;

/** Mods whose event listeners somebody has read. */
final class KnownListeners {
	/** The class that registers the listeners of a mod, and the version of the mod. */
	record Mod(String id, String version) { }

	private final Map<String, Mod> read;
	private final Function<String, String> installed;

	/** @param installed gives the version of a mod on this server */
	KnownListeners(Map<String, Mod> read, Function<String, String> installed) {
		this.read = read;
		this.installed = installed;
	}

	boolean areAll(Object[] listeners) {
		for (Object listener : listeners) {
			Mod mod = read.get(listener.getClass().getNestHost().getName()); // a lambda belongs to the class in which it is written
			if (mod == null || !mod.version.equals(installed.apply(mod.id))) return false;
		}

		return true;
	}
}
