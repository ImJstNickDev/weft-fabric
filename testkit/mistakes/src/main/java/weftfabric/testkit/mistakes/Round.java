/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.ArrayList;
import java.util.List;

/** The loop over the entities of a level. On a server with threads this is the part that runs in several places at once. */
public final class Round {
	/** Two points that are further from each other than this are never in the same area of a test machine. */
	public static final double FAR = 128;

	private static final List<Runnable> AFTERWARDS = new ArrayList<>();
	private static boolean running;

	private Round() {
	}

	public static boolean isRunning() {
		return running;
	}

	/** Does this when all entities have had their turn. */
	public static void later(Runnable action) {
		AFTERWARDS.add(action);
	}

	public static void run(Runnable round) {
		running = true;

		try {
			round.run();
		} finally {
			running = false;
			AFTERWARDS.forEach(Runnable::run);
			AFTERWARDS.clear();
		}
	}
}
