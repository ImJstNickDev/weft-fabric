/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;

/**
 * Everything we know and want before the first mixin config is registered.
 *
 * @param reviewed handlers of other mods that a feature may bypass, see {@link Bypassed.Conflict#key}
 */
record Plan(Inventory inventory, Rules rules, List<FeatureSwitch> features, Set<String> reviewed, RequiredHandlers required) {
	/** The mod nested in the loader. */
	static final String RUNTIME_MOD = "weft-fabric";
	static final String REVIEWED_FILE = "weft-fabric.reviewed.txt";

	static Plan make(Path server, List<ModFiles> mods) throws IOException {
		Inventory inventory = new Inventory(mods);
		Rules rules = Rules.read(server.resolve("config/weft-fabric/rules.toml"));
		Map<String, String> versions = new HashMap<>();
		for (ModFiles mod : mods) versions.put(mod.id(), mod.version());
		List<FeatureSwitch> features = new ArrayList<>();
		Set<String> reviewed = new HashSet<>();
		ModFiles runtime = mods.stream().filter(mod -> mod.id().equals(RUNTIME_MOD)).findFirst().orElse(null);

		if (runtime != null) {
			List<String> quarantined = quarantine(server).entries();

			for (FeatureList.Feature feature : FeatureList.read(new InputStreamReader(new ByteArrayInputStream(runtime.read(FeatureList.FILE)), StandardCharsets.UTF_8)).features()) {
				FeatureSwitch.Choice wanted = FeatureSwitch.wanted(feature, versions, quarantined, System::getProperty, rules.features());
				features.add(withMixins(new FeatureSwitch(feature, wanted), inventory, rules));
			}

			inventory.mixins.values().stream().filter(mixin -> mixin.mod().equals(RUNTIME_MOD)).map(ModMixin::name)
					.filter(name -> features.stream().noneMatch(feature -> feature.mixinNames().contains(name)))
					.forEach(name -> inventory.problems.add(name + " belongs to no feature, so it is not applied"));

			byte[] text = runtime.read(REVIEWED_FILE);
			if (text != null) reviewed.addAll(ListFile.entries(new String(text, StandardCharsets.UTF_8)).stream().map(line -> line.replaceFirst("^((\\S+ ){3}\\S+).*", "$1")).toList());
		}

		try (InputStream input = Plan.class.getResourceAsStream("required-handlers.txt")) {
			RequiredHandlers required = new RequiredHandlers(ListFile.entries(new String(input.readAllBytes(), StandardCharsets.UTF_8)), versions.keySet(), inventory);
			return new Plan(inventory, rules, features, reviewed, required);
		}
	}

	/** Called for every class that Mixin reads, no matter if it is a mixin or a target. */
	void changeMixin(ClassNode node) {
		String name = node.name.replace('/', '.');
		if (!inventory.mixins.containsKey(name) && !inventory.addLate(node)) return;

		rules.apply(node);
		boolean ours = inventory.mixins.get(name).mod().equals(RUNTIME_MOD);
		if (ours && features.stream().noneMatch(feature -> feature.isOn() && feature.mixinNames().contains(name))) MixinEdits.leaveOut(node);
	}

	boolean isReviewed(FeatureSwitch feature, Bypassed.Conflict conflict) {
		return reviewed.contains(conflict.key(feature.feature.name()));
	}

	static ListFile quarantine(Path server) {
		return new ListFile(server.resolve("config/weft-fabric/quarantine.txt"), "Features that produced invalid code. They stay off until their line is removed.");
	}

	private static FeatureSwitch withMixins(FeatureSwitch ret, Inventory inventory, Rules rules) {
		for (String name : ret.mixinNames()) {
			ModMixin mixin = inventory.mixins.get(name);
			ModMixin applied = mixin == null ? null : rules.apply(mixin);

			if (applied == null || !applied.changes().equals(mixin.changes())) {
				ret.switchOff(name + " does not exist or a rule leaves out a part of it");
			} else {
				ret.add(applied);
			}
		}

		return ret;
	}
}
