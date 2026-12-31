/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.tree.ClassNode;

import net.fabricmc.loader.impl.util.log.Log;

/**
 * What the owner of the server wrote into rules.toml.
 *
 * @param handlers mixin class and method, joined with a #
 */
record Rules(Map<String, String> features, List<String> configs, List<String> mixins, List<String> handlers, Map<String, Integer> priorities) {
	static final Rules NONE = new Rules(Map.of(), List.of(), List.of(), List.of(), Map.of());

	/** Creates the file with an explanation if there is none. */
	static Rules read(Path file) throws IOException {
		if (Files.notExists(file)) {
			try (InputStream template = Rules.class.getResourceAsStream("rules.toml")) {
				Files.createDirectories(file.getParent());
				Files.copy(template, file);
			} catch (IOException e) {
				Log.warn(Governance.LOG, "weft-fabric could not create " + file, e);
			}

			return NONE;
		}

		try {
			return parse(Files.readString(file));
		} catch (CharacterCodingException e) {
			throw new IllegalArgumentException(file + " is not in UTF-8", e);
		} catch (IllegalArgumentException e) {
			throw new IllegalArgumentException(file + ", " + e.getMessage());
		}
	}

	static Rules parse(String text) {
		Map<String, String> features = new LinkedHashMap<>();
		Map<String, List<String>> leftOut = new LinkedHashMap<>(Map.of("configs", List.of(), "mixins", List.of(), "handlers", List.of()));
		Map<String, Integer> priorities = new LinkedHashMap<>();

		Toml.read(text).forEach((table, entries) -> entries.forEach((key, value) -> {
			if (table.equals("features") && value instanceof String state) {
				features.put(key, state);
			} else if (table.equals("leave-out") && leftOut.containsKey(key) && value instanceof List<?> names) {
				leftOut.put(key, names.stream().map(String.class::cast).toList());
			} else if (table.equals("priority") && value instanceof Integer priority) {
				priorities.put(key, priority);
			} else {
				throw new IllegalArgumentException("[" + table + "] " + key + " = " + value + " is not a rule");
			}
		}));

		return new Rules(features, leftOut.get("configs"), leftOut.get("mixins"), leftOut.get("handlers"), priorities);
	}

	/** The mixin as it will be applied, or null if it is left out. */
	ModMixin apply(ModMixin mixin) {
		if (configs.contains(mixin.config()) || mixins.contains(mixin.name())) return null;

		List<ModMixin.Change> changes = mixin.changes().stream().filter(change -> !handlers.contains(mixin.name() + '#' + change.name())).toList();
		return new ModMixin(mixin.mod(), mixin.config(), mixin.name(), mixin.kind(), mixin.targets(), priorities.getOrDefault(mixin.name(), mixin.priority()),
				mixin.interfaces(), mixin.fields(), changes);
	}

	/** Does the same with the class that Mixin is about to read. Whole configs are never registered in the first place. */
	void apply(ClassNode mixin) {
		String name = mixin.name.replace('/', '.');
		if (mixins.contains(name)) MixinEdits.leaveOut(mixin);
		if (priorities.containsKey(name)) MixinEdits.setPriority(mixin, priorities.get(name));

		for (String handler : handlers) {
			if (handler.startsWith(name + '#')) MixinEdits.leaveOut(mixin, handler.substring(name.length() + 1));
		}
	}

	/**
	 * Every rule in words, with false if nothing on this server fits. Switches of features that exist are left out: the state
	 * of a feature says where it comes from.
	 */
	Map<String, Boolean> matches(Inventory inventory, Collection<String> knownFeatures) {
		Map<String, Boolean> ret = new LinkedHashMap<>();
		features.keySet().stream().filter(name -> !knownFeatures.contains(name)).forEach(name -> ret.put("feature " + name, false));
		configs.forEach(name -> ret.put("leave out config " + name, inventory.configs.stream().anyMatch(config -> config.name().equals(name))));
		mixins.forEach(name -> ret.put("leave out mixin " + name, inventory.mixins.containsKey(name)));

		for (String name : handlers) {
			ModMixin mixin = inventory.mixins.get(name.substring(0, Math.max(0, name.indexOf('#'))));
			ret.put("leave out handler " + name, mixin != null && mixin.changes().stream().anyMatch(change -> name.equals(mixin.name() + '#' + change.name())));
		}

		priorities.forEach((name, priority) -> ret.put("priority of " + name + " = " + priority, inventory.mixins.containsKey(name)));
		return ret;
	}
}
