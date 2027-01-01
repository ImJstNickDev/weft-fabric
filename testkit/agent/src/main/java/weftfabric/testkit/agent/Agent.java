/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.Instrumentation;

/**
 * Runs before the game. With {@code -javaagent:JAR} all randomness is repeatable, with {@code -javaagent:JAR=ledger} the
 * bytes of all classes are recorded as well.
 *
 * <p>The manifest puts this jar on the boot class path: only there it is visible for the patched classes of the JDK, and
 * the probe finds the same copy.
 */
public final class Agent {
	private static final Patches PATCHES = new Patches();

	private Agent() {
	}

	public static void premain(String options, Instrumentation instrumentation) throws Exception {
		if ("ledger".equals(options)) {
			instrumentation.addTransformer(new Ledger());
		} else if (options != null) {
			throw new IllegalArgumentException("unknown option " + options);
		}

		PATCHES.install(instrumentation);
	}

	/** False as long as Minecraft would still take its seeds from the clock. */
	public static boolean isMinecraftPatched() {
		return PATCHES.isMinecraftDone();
	}
}
