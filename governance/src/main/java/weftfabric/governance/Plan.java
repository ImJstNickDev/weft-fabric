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
		Set<String> reviewed = new HashSet<>(), forMissingMods = new HashSet<>();
		ModFiles runtime = mods.stream().filter(mod -> mod.id().equals(RUNTIME_MOD)).findFirst().orElse(null);

		if (runtime != null) {
			List<String> quarantined = quarantine(server).entries();

			for (FeatureList.Feature listed : FeatureList.read(new InputStreamReader(new ByteArrayInputStream(runtime.read(FeatureList.FILE)), StandardCharsets.UTF_8)).features()) {
				FeatureList.Feature feature = listed.with(versions.keySet());
				FeatureSwitch.Choice wanted = FeatureSwitch.wanted(feature, versions, quarantined, System::getProperty, rules.features());
				features.add(withMixins(new FeatureSwitch(feature, wanted), inventory, rules));
				listed.parts().stream().filter(part -> !feature.parts().contains(part)).forEach(part -> forMissingMods.addAll(part.mixins()));
			}

			checkParts(features, mods);

			readShared(features, runtime, inventory);
			addUsers(features, new FieldUsers(shared(features), inventory).find());

			inventory.mixins.values().stream().filter(mixin -> mixin.mod().equals(RUNTIME_MOD)).map(ModMixin::name)
					.filter(name -> features.stream().noneMatch(feature -> feature.mixinNames().contains(name)))
					.filter(name -> !forMissingMods.contains(name.substring(FeatureSwitch.MIXIN_PACKAGE.length())))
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

	/** What a feature changes in a mod is right for the code that somebody has read, and only for that. */
	private static void checkParts(List<FeatureSwitch> features, List<ModFiles> mods) throws IOException {
		for (FeatureSwitch feature : features) {
			for (ModFiles mod : mods) {
				for (FeatureList.Part part : feature.feature.parts()) {
					if (!feature.isOn() || !part.mod().equals(mod.id())) continue;

					String code = mod.code();
					if (!code.equals(part.code())) feature.switchOff("it is made for " + mod.id() + " " + part.version() + " with the code " + part.code() + ", not for " + mod.version() + " with the code " + code);
				}
			}
		}
	}

	/** Reads what the features declare about the final code. */
	private static void readShared(List<FeatureSwitch> features, ModFiles runtime, Inventory inventory) throws IOException {
		Map<String, Map<String, String>> names = inventory.names(RUNTIME_MOD);
		ClassFiles ours = new ClassFiles(runtime::readClass);

		for (FeatureSwitch feature : features) {
			for (String name : feature.sharedNames()) {
				try {
					ClassNode node = ours.find(name.replace('.', '/'));
					ModMixin mixin = node == null ? null : ModMixin.read(MixinConfigFile.UNKNOWN, names, node);
					if (mixin == null) throw new IllegalArgumentException("there is no such class with @Mixin");

					List<SharedMember> members = SharedReader.read(node, mixin.targets(), ours);
					String target = mixin.targets().get(0);
					// the search for users of a field does not look into the libraries of the game
					if (inventory.readClass(target) == null) throw new IllegalArgumentException("there is no class " + target + " in the game or in a mod");

					members.forEach(member -> feature.add(member, target));
				} catch (IllegalArgumentException e) {
					feature.switchOff(name + ": " + e.getMessage());
				}
			}
		}
	}

	/** What the features that are on want changed after all mixins. */
	private static List<SharedMember> shared(List<FeatureSwitch> features) {
		return features.stream().filter(FeatureSwitch::isOn).flatMap(feature -> feature.shared.members().stream()).toList();
	}

	private static void addUsers(List<FeatureSwitch> features, Map<SharedMember, Set<String>> users) {
		for (FeatureSwitch feature : features) {
			for (SharedMember member : feature.shared.members()) users.getOrDefault(member, Set.of()).forEach(name -> feature.add(member, name));
		}
	}

	/** Mixins that were added late can use these fields too. Nothing else may ask for the targets of the features meanwhile. */
	void addLateUsers() {
		addUsers(features, new FieldUsers(shared(features), inventory).findLate());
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
