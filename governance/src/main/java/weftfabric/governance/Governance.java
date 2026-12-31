/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import weftfabric.launch.Features;
import weftfabric.launch.LaunchHooks;

import net.fabricmc.loader.impl.ModContainerImpl;
import net.fabricmc.loader.impl.launch.FabricLauncherBase;
import net.fabricmc.loader.impl.util.log.Log;
import net.fabricmc.loader.impl.util.log.LogCategory;

/** Decides which mixins are applied and what the final code of the game looks like. */
public final class Governance extends LaunchHooks {
	static final LogCategory LOG = LogCategory.createCustom("weft-fabric");

	private volatile MissingClasses missingClasses;

	public Governance() { }

	@Override
	public boolean acceptMixinConfig(ModContainerImpl mod, String config) {
		return true;
	}

	@Override
	public void beforeGame(ClassLoader gameClassLoader) {
		Map<String, Features.State> decision = new TreeMap<>();

		for (FeatureList.Feature feature : readFeatures()) {
			decision.put(feature.name(), requestedState(feature));
		}

		Features.decide(decision);
		missingClasses = MissingClasses.create(gameClassLoader);
		Log.info(LOG, "Features: %s", decision.isEmpty() ? "none" : decision);
	}

	@Override
	public boolean isKnownMissing(String name) {
		MissingClasses missing = missingClasses;
		return missing != null && missing.isKnown(name);
	}

	@Override
	public void classMissing(String name) {
		MissingClasses missing = missingClasses;
		if (missing != null) missing.add(name);
	}

	@Override
	public void classPathChanged() {
		MissingClasses missing = missingClasses;
		if (missing != null) missing.clear();
	}

	private static List<FeatureList.Feature> readFeatures() {
		try (InputStream input = FabricLauncherBase.getLauncher().getResourceAsStream(FeatureList.FILE)) {
			if (input == null) return List.of();

			return FeatureList.read(new InputStreamReader(input, StandardCharsets.UTF_8)).features();
		} catch (IOException e) {
			Log.error(LOG, "Could not read the feature list, everything stays off", e);
			return List.of();
		}
	}

	private static Features.State requestedState(FeatureList.Feature feature) {
		String wish = System.getProperty("weftfabric." + feature.name(), System.getProperty("weftfabric.all", feature.onByDefault() ? "true" : "false"));

		return switch (wish) {
		case "true" -> Features.State.ON;
		case "verify" -> Features.State.VERIFY;
		case "false" -> Features.State.OFF;
		default -> throw new IllegalArgumentException("-Dweftfabric." + feature.name() + " must be true, false or verify, not " + wish);
		};
	}
}
