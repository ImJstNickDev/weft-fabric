/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import weftfabric.launch.Features.State;

public class FeatureSwitchTest {
	static FeatureList.Feature feature(boolean onByDefault, String needsMod) {
		return new FeatureList.Feature("fast", onByDefault, "summary", List.of("FastMixin"), List.of(), null, needsMod, null, List.of());
	}

	private static FeatureSwitch.Choice wanted(boolean onByDefault, List<String> quarantined, Map<String, String> properties, Map<String, String> rules) {
		return FeatureSwitch.wanted(feature(onByDefault, null), Map.of(), quarantined, properties::get, rules);
	}

	@Test
	public void theFirstWishWins() {
		Map<String, String> none = Map.of(), rule = Map.of("fast", "verify", "other", "on"), all = Map.of("weftfabric.all", "off"), own = Map.of("weftfabric.all", "off", "weftfabric.fast", "on");

		assertEquals(new FeatureSwitch.Choice(State.OFF, "default", false), wanted(false, List.of(), none, none));
		assertEquals(new FeatureSwitch.Choice(State.ON, "default", false), wanted(true, List.of("other"), none, none));
		assertEquals(new FeatureSwitch.Choice(State.VERIFY, "rules.toml", false), wanted(true, List.of(), none, rule));
		assertEquals(new FeatureSwitch.Choice(State.OFF, "-Dweftfabric.all", false), wanted(true, List.of(), all, rule));
		assertEquals(new FeatureSwitch.Choice(State.ON, "-Dweftfabric.fast", false), wanted(false, List.of(), own, rule));
		assertEquals(new FeatureSwitch.Choice(State.OFF, "it is in quarantine.txt", true), wanted(true, List.of("fast"), own, rule));
	}

	@Test
	public void acceptsTheWordsOfFlagsAndRules() {
		for (var word : Map.of("on", State.ON, "true", State.ON, "off", State.OFF, "false", State.OFF, "verify", State.VERIFY).entrySet()) {
			assertEquals(word.getValue(), wanted(true, List.of(), Map.of("weftfabric.fast", word.getKey()), Map.of()).state());
		}

		FeatureSwitch.Choice wrong = wanted(true, List.of(), Map.of("weftfabric.fast", "yes"), Map.of());
		assertEquals(State.OFF, wrong.state());
		assertTrue(wrong.problem());
	}

	@Test
	public void staysSilentWithoutTheModItIsFor() {
		assertEquals(State.ON, FeatureSwitch.wanted(feature(true, "mod"), Map.of("mod", "1.0"), List.of(), Map.<String, String>of()::get, Map.of()).state());

		FeatureSwitch.Choice missing = FeatureSwitch.wanted(feature(true, "mod"), Map.of("other", "1.0"), List.of("fast"), Map.<String, String>of()::get, Map.of());
		assertEquals(State.OFF, missing.state());
		assertNull(missing.reason());
	}

	@Test
	public void isOffWithAVersionThatNobodyHasRead() {
		FeatureList.Feature feature = new FeatureList.Feature("fast", true, "summary", List.of("FastMixin"), List.of(), null, "mod", "1.0", List.of());
		Map<String, String> forced = Map.of("weftfabric.fast", "on");

		assertEquals(State.ON, FeatureSwitch.wanted(feature, Map.of("mod", "1.0"), List.of(), forced::get, Map.of()).state());
		assertEquals(new FeatureSwitch.Choice(State.OFF, "it is made for mod 1.0, not for 1.1", true), FeatureSwitch.wanted(feature, Map.of("mod", "1.1"), List.of(), forced::get, Map.of()));
		assertNull(FeatureSwitch.wanted(feature, Map.of(), List.of(), forced::get, Map.of()).reason());
	}

	@Test
	public void keepsTheFirstReasonForBeingOff() {
		FeatureSwitch feature = new FeatureSwitch(feature(true, null), wanted(true, List.of(), Map.of(), Map.of()));
		feature.switchOff("first");
		feature.switchOff("second");
		assertEquals(new FeatureSwitch.Choice(State.OFF, "first", true), feature.choice());
	}
}
