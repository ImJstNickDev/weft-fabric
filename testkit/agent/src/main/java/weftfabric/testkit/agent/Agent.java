/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.Instrumentation;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Runs before the game. With {@code -javaagent:JAR} all randomness is repeatable. Behind a {@code =} come more words with
 * commas between them: {@code ledger} records the bytes of all classes, {@code stall} lets area threads sleep before locks,
 * {@code touches} looks for things that two areas use, and {@code free} leaves the randomness as it is.
 *
 * <p>The manifest puts this jar on the boot class path: only there it is visible for the patched classes of the JDK, and
 * the probe finds the same copy.
 */
public final class Agent {
	private static final Patches PATCHES = new Patches();

	private Agent() {
	}

	public static void premain(String options, Instrumentation instrumentation) throws Exception {
		Set<String> words = options == null ? new HashSet<>() : new HashSet<>(List.of(options.split(",")));
		if (words.remove("ledger")) instrumentation.addTransformer(new Ledger());
		if (words.remove("stall")) instrumentation.addTransformer(new LockStalls());

		if (words.remove("touches")) {
			ThreadLocals.install(instrumentation);
			new TouchedCollections().install(instrumentation);
			instrumentation.addTransformer(new TouchedClasses());
		}

		if (!words.remove("free")) PATCHES.install(instrumentation);
		if (!words.isEmpty()) throw new IllegalArgumentException("unknown options " + words);
	}

	/** False as long as Minecraft would still take its seeds from the clock. */
	public static boolean isMinecraftPatched() {
		return PATCHES.isMinecraftDone();
	}
}
