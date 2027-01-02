/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;

/** Says what we changed in this start: a few lines for the log and all details for weft-fabric/features.txt. */
final class Report {
	private final Plan plan;
	private final Map<String, Boolean> rules;

	/** The gate must be done, because late mixins and the final decisions are part of the report. */
	Report(Plan plan) {
		this.plan = plan;
		this.rules = plan.rules().matches(plan.inventory(), plan.features().stream().map(feature -> feature.feature.name()).toList());
	}

	/** True if something is not as the owner wanted it. */
	boolean hasProblems() {
		return rules.containsValue(false) || !plan.inventory().problems.isEmpty() || plan.features().stream().anyMatch(feature -> feature.choice().problem());
	}

	String summary(long millis) {
		List<FeatureSwitch> shown = plan.features().stream().filter(feature -> feature.choice().reason() != null).toList();
		StringBuilder ret = new StringBuilder("weft-fabric: ");
		ret.append(shown.stream().filter(FeatureSwitch::isOn).count()).append(" of ").append(shown.size()).append(" features are on, ").append(millis).append(" ms used");

		for (FeatureSwitch feature : shown) {
			ret.append("\n\t- ").append(state(feature));
			if (feature.bypassed == null) continue;

			Map<String, StringBuilder> missing = new LinkedHashMap<>();

			for (Bypassed.Conflict conflict : feature.bypassed.conflicts()) {
				if (plan.isReviewed(feature, conflict)) continue;

				missing.computeIfAbsent(conflict.key(feature.feature.name()), key -> new StringBuilder()).append("\n\t\t\tin ").append(conflict.method());
			}

			if (!missing.isEmpty()) ret.append("\n\t  If a change is harmless, add its line to ").append(Plan.REVIEWED_FILE).append(':');
			missing.forEach((key, methods) -> ret.append("\n\t\t").append(key).append(" <why it is harmless>").append(methods));
		}

		rules.forEach((rule, applied) -> ret.append(applied ? "\n\t- rule applied: " : "\n\t- rule WITHOUT EFFECT, there is nothing with this name: ").append(rule));
		if (!plan.inventory().problems.isEmpty()) ret.append("\n\t- PROBLEMS with the list of mixins, see weft-fabric/features.txt");
		return ret.toString();
	}

	String details() {
		StringBuilder ret = new StringBuilder("# What weft-fabric changes on this server. Written at every start.\n");

		for (FeatureSwitch feature : plan.features()) {
			ret.append('\n').append(state(feature)).append("\n\t").append(feature.feature.summary()).append('\n');
			for (ModMixin mixin : feature.mixins) ret.append("\tchanges ").append(String.join(", ", mixin.targets())).append(" with ").append(mixin.name()).append('\n');
			for (String line : feature.shared.lines()) ret.append('\t').append(line).append('\n');
			if (feature.bypassed == null) continue;

			for (Member method : feature.bypassed.methods()) {
				ret.append("\tleaves out ").append(method).append('\n');

				for (Bypassed.Conflict conflict : feature.bypassed.conflicts()) {
					if (!conflict.method().equals(method)) continue;

					ret.append(plan.isReviewed(feature, conflict) ? "\t\treviewed: " : "\t\tNOT REVIEWED: ").append(conflict.key(feature.feature.name())).append('\n');
					ret.append("\t\t\t").append(conflict.change()).append('\n');
				}
			}
		}

		if (!plan.inventory().problems.isEmpty()) ret.append("\nProblems with the list of mixins. What is not in there cannot be a conflict with a feature:\n");
		for (String problem : new TreeSet<>(plan.inventory().problems)) ret.append('\t').append(problem).append('\n');
		return ret.toString();
	}

	private static String state(FeatureSwitch feature) {
		FeatureSwitch.Choice choice = feature.choice();
		return feature.feature.name() + ": " + choice.state().name().toLowerCase(Locale.ROOT) + (choice.problem() ? ", " : " (") + choice.reason() + (choice.problem() ? "" : ")");
	}
}
