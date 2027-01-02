/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.Arrays;

/** What happened in one of the two loops while areas shared it. Only the server thread has it, at rest. */
final class RunCounts {
	long forks, rounds;
	/** How often all stood in the middle of a round for turns that had to be alone. */
	long stops;
	/** All turns that were alone, also those without a {@link Reason}: the whole area was alone, or the member had left it. */
	long aloneTurns, aloneNanos;
	/** See {@link Tally}. */
	final long[] alone = new long[Reason.values().length];
	final long[] calls = new long[Crossing.values().length + 1];
	/** What the areas wrote down for the tables of their level. */
	long notes;

	/** From the start of a round to its end, and the same once for each thread that took part. */
	long roundNanos, threadNanos;
	/** In rounds: what all areas took together, and the dearest one of each fork. */
	long areaNanos, dearestNanos;

	private long roundStart;

	void startRound() {
		roundStart = System.nanoTime();
	}

	void endRound(int threads) {
		long time = System.nanoTime() - roundStart;
		roundNanos += time;
		threadNanos += time * Math.max(threads, 1);
	}

	/** One area at the end of a fork. */
	void add(Tally area, long newNotes) {
		addTo(alone, area.alone);
		addTo(calls, area.calls);
		notes += newNotes;
		aloneNanos += area.aloneNanos;
		areaNanos += area.roundNanos;
		dearestNanos = Math.max(dearestNanos, area.roundNanos);
	}

	void add(RunCounts other) {
		forks += other.forks;
		rounds += other.rounds;
		stops += other.stops;
		aloneTurns += other.aloneTurns;
		aloneNanos += other.aloneNanos;
		addTo(alone, other.alone);
		addTo(calls, other.calls);
		notes += other.notes;
		roundNanos += other.roundNanos;
		threadNanos += other.threadNanos;
		areaNanos += other.areaNanos;
		dearestNanos += other.dearestNanos;
	}

	private static void addTo(long[] sums, long[] more) {
		Arrays.setAll(sums, i -> sums[i] + more[i]);
	}

	/** Late calls of all kinds. */
	long lateCalls() {
		return Arrays.stream(calls).sum();
	}
}
