/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;

import weftfabric.launch.Features;

/** One feature on this server. It starts as the owner wants it, after that it can only go off. */
final class FeatureSwitch {
	static final String MIXIN_PACKAGE = "weftfabric.runtime.mixin.";

	/**
	 * What the feature does and why.
	 *
	 * @param reason null if there is nothing to say, because the feature is made for a mod that is not installed
	 * @param problem true if this is not what the owner wanted
	 */
	record Choice(Features.State state, String reason, boolean problem) { }

	final FeatureList.Feature feature;
	final List<ModMixin> mixins = new ArrayList<>();
	/** What it wants changed after all mixins. */
	final SharedChanges shared = new SharedChanges();
	/** All classes that it changes. */
	final Set<String> targets = new TreeSet<>();
	/** What the feature leaves out and who changed it, null if nobody looked yet or if there is nothing to look at. */
	Bypassed bypassed;
	private volatile Choice choice;

	FeatureSwitch(FeatureList.Feature feature, Choice choice) {
		this.feature = feature;
		this.choice = choice;
	}

	/** {@code mods} are the versions by id, {@code properties} those of the command line, {@code rules} the wishes in rules.toml by feature name. */
	static Choice wanted(FeatureList.Feature feature, Map<String, String> mods, Collection<String> quarantined, UnaryOperator<String> properties, Map<String, String> rules) {
		String name = feature.name();
		String version = feature.needsMod() == null ? null : mods.get(feature.needsMod());
		if (feature.needsMod() != null && version == null) return new Choice(Features.State.OFF, null, false);
		if (quarantined.contains(name)) return new Choice(Features.State.OFF, "it is in quarantine.txt", true);

		if (feature.needsVersion() != null && !feature.needsVersion().equals(version)) {
			return new Choice(Features.State.OFF, "it is made for " + feature.needsMod() + " " + feature.needsVersion() + ", not for " + version, true);
		}

		for (String property : List.of("weftfabric." + name, "weftfabric.all")) {
			if (properties.apply(property) != null) return choice(properties.apply(property), "-D" + property);
		}

		if (rules.containsKey(name)) return choice(rules.get(name), "rules.toml");
		return choice(feature.onByDefault() ? "on" : "off", "default");
	}

	private static Choice choice(String value, String source) {
		return switch (value) {
		case "on", "true" -> new Choice(Features.State.ON, source, false);
		case "off", "false" -> new Choice(Features.State.OFF, source, false);
		case "verify" -> new Choice(Features.State.VERIFY, source, false);
		default -> new Choice(Features.State.OFF, source + " says \"" + value + "\", but only on, off and verify are possible", true);
		};
	}

	void add(ModMixin mixin) {
		mixins.add(mixin);
		targets.addAll(mixin.targets());
	}

	/** The class has the member or uses it. */
	void add(SharedMember member, String className) {
		shared.add(member, className);
		targets.add(className);
	}

	/** True if the feature makes no sense without the class. One that only uses a field may be missing. */
	boolean needs(String className) {
		return mixins.stream().anyMatch(mixin -> mixin.targets().contains(className)) || shared.members().stream().anyMatch(member -> member.member().owner().equals(className.replace('.', '/')));
	}

	Choice choice() {
		return choice;
	}

	boolean isOn() {
		return choice.state() != Features.State.OFF;
	}

	/** The first reason stays. */
	void switchOff(String reason) {
		if (isOn()) choice = new Choice(Features.State.OFF, reason, true);
	}

	/** The class names of all its mixins, even of those that do not exist. */
	Set<String> mixinNames() {
		return feature.mixins().stream().map(name -> MIXIN_PACKAGE + name).collect(Collectors.toSet());
	}

	/** The classes that declare changes of the final code. They look like mixins, so they are in the same package. */
	List<String> sharedNames() {
		return feature.shared().stream().map(name -> MIXIN_PACKAGE + name).toList();
	}
}
