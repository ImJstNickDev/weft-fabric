/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

/** What one area has counted in a fork. Whoever works for the area writes it, so no two threads share one. */
final class Tally {
	/** Turns that had to be alone, by {@link Reason}. */
	final long[] alone = new long[Reason.values().length];
	/** Late calls, by {@link Crossing}. The last number counts what the engine needed for itself. */
	final long[] calls = new long[Crossing.values().length + 1];
	/** How long its turns took, those in rounds and those alone. */
	long roundNanos, aloneNanos;
	private long start;

	void addAlone(Reason reason) {
		alone[reason.ordinal()]++;
	}

	void addCall(@Nullable Crossing crossing) {
		calls[crossing == null ? calls.length - 1 : crossing.ordinal()]++;
	}

	void startWork() {
		start = System.nanoTime();
	}

	void endWork(boolean isInRound) {
		long time = System.nanoTime() - start;

		if (isInRound) {
			roundNanos += time;
		} else {
			aloneNanos += time;
		}
	}
}
