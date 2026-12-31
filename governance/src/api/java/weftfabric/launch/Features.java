/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.launch;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/**
 * Which parts of weft-fabric are on. Decided once, before the first class of the game is defined, and never changed
 * while the server runs, so callers may keep the answer in a {@code static final} field.
 *
 * <p>A feature that nobody decided about is off.
 */
public final class Features {
	/** What a feature does. */
	public enum State {
		/** The original code runs. */
		OFF,
		/** The faster code runs. */
		ON,
		/** Both run and are compared. The original result counts, so this is safe but slow. */
		VERIFY
	}

	private static volatile Map<String, State> states = Collections.emptyMap();
	private static volatile boolean decided;

	private Features() { }

	/** True if the feature takes part at all: the handler must then look at {@link #isVerified}. */
	public static boolean isOn(String name) {
		return state(name) != State.OFF;
	}

	public static boolean isVerified(String name) {
		return state(name) == State.VERIFY;
	}

	public static State state(String name) {
		if (!decided) throw new IllegalStateException("Feature " + name + " was asked for before weft-fabric decided what is on");

		return states.getOrDefault(name, State.OFF);
	}

	/** All features with their state, for reports. */
	public static Map<String, State> all() {
		return states;
	}

	/** Called exactly once by the loader side. */
	public static synchronized void decide(Map<String, State> decision) {
		if (decided) throw new IllegalStateException("Features are already decided");

		states = Collections.unmodifiableMap(new HashMap<>(decision));
		decided = true;
	}
}
