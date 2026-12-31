/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.objectweb.asm.ClassReader;

/** Handlers of other mods that must keep working, for example the ones behind intended dupes. */
final class RequiredHandlers {
	private record Entry(ModMixin mixin, ModMixin.Change handler) { }

	/** What is missing already, before any class is made. */
	final List<String> problems = new ArrayList<>();
	private final List<Entry> entries = new ArrayList<>();

	/** Each line has a mod id, a mixin class and a method of it. Mods that are not installed do not count. */
	RequiredHandlers(List<String> lines, Collection<String> mods, Inventory inventory) {
		for (String line : lines) {
			String[] parts = line.split(" ");
			if (!mods.contains(parts[0])) continue;

			ModMixin mixin = inventory.mixins.get(parts[1]);
			ModMixin.Change handler = mixin == null ? null : mixin.changes().stream().filter(change -> change.name().equals(parts[2])).findFirst().orElse(null);

			if (handler != null) {
				entries.add(new Entry(mixin, handler));
			} else {
				problems.add(parts[1] + '#' + parts[2] + " does not exist in the installed version of " + parts[0]);
			}
		}
	}

	/** Returns what is missing in a class after all mixins. */
	List<String> check(String className, byte[] afterMixins) {
		List<String> ret = new ArrayList<>();

		for (Entry entry : entries) {
			if (!entry.mixin.targets().contains(className)) continue;

			String problem = new FinalClass(ModMixin.parse(new ClassReader(afterMixins))).problem(entry.mixin, entry.handler);
			if (problem != null) ret.add(problem);
		}

		return ret;
	}
}
