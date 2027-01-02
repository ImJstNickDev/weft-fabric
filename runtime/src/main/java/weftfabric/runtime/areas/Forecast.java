/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.LongStream;

/**
 * How long a loop would take with several threads. The turns of an area are a line: stretches that may run beside other
 * areas, with alone turns between them. In each round the server thread first makes the next alone turns of all lines, one
 * after another. Then the threads take the next stretches, the dearest one first, and the round is over when all are done.
 */
final class Forecast {
	/** With how many threads the loop is estimated. */
	static final List<Integer> THREADS = List.of(2, 3, 4, 6);
	/** What it costs to wake the threads, to wait for the last one and to add up what they noted. The guess of the plan. */
	static final long ROUND_NANOS = 40_000;

	/** The turns of one area, in their order. */
	static final class Line {
		/** In turns: alone turns, then a stretch that may run beside others. Each pair belongs to one round. */
		private final List<long[]> rounds = new ArrayList<>();
		private boolean lastWasAlone;

		void add(long nanos, boolean isAlone) {
			if (rounds.isEmpty() || isAlone && !lastWasAlone) rounds.add(new long[2]);
			rounds.getLast()[isAlone ? 0 : 1] += nanos;
			lastWasAlone = isAlone;
		}

		private long nanos(int round, int part) {
			return round < rounds.size() ? rounds.get(round)[part] : 0;
		}
	}

	private final List<Line> lines;
	/** How often several areas would run. */
	final int rounds;
	final long aloneNanos;

	Forecast(List<Line> lines) {
		this.lines = lines;
		int count = 0;
		long alone = 0;

		for (int i = 0; i < length(); i++) {
			int round = i;
			if (lines.stream().anyMatch(line -> line.nanos(round, 1) > 0)) count++;
			alone += lines.stream().mapToLong(line -> line.nanos(round, 0)).sum();
		}

		this.rounds = count;
		this.aloneNanos = alone;
	}

	private int length() {
		return lines.stream().mapToInt(line -> line.rounds.size()).max().orElse(0);
	}

	/** The part of the loop in which several areas run. */
	long sharedNanos(int threads) {
		long sum = 0;
		for (int i = 0; i < length(); i++) sum += roundNanos(i, threads);
		return sum;
	}

	/** The whole loop. */
	long nanos(int threads) {
		return aloneNanos + sharedNanos(threads) + rounds * ROUND_NANOS;
	}

	private long roundNanos(int round, int threads) {
		long[] busy = new long[threads];

		for (long stretch : dearestFirst(lines.stream().mapToLong(line -> line.nanos(round, 1)))) {
			Arrays.sort(busy);
			busy[0] += stretch;
		}

		return Arrays.stream(busy).max().getAsLong();
	}

	static long[] dearestFirst(LongStream nanos) {
		return nanos.boxed().sorted(Comparator.reverseOrder()).mapToLong(Long::longValue).toArray();
	}
}
