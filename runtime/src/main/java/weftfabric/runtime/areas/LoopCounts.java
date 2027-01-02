/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/** One of the two loops that the engine would share, added up over all levels and measured ticks. */
final class LoopCounts {
	long turns;
	long nanos;
	/** From here on only in levels with several areas, because nothing is shared in the others. */
	long dividedNanos;
	long aloneNanos;
	long rounds;
	/** For each number of threads: the whole loop, and the part of it in which several areas run. */
	final long[] forecastNanos = new long[Forecast.THREADS.size()];
	final long[] sharedNanos = new long[Forecast.THREADS.size()];

	void addForecast(Forecast forecast, long duration) {
		dividedNanos += duration;
		aloneNanos += forecast.aloneNanos;
		rounds += forecast.rounds;

		for (int i = 0; i < forecastNanos.length; i++) {
			forecastNanos[i] += forecast.nanos(Forecast.THREADS.get(i));
			sharedNanos[i] += forecast.sharedNanos(Forecast.THREADS.get(i));
		}
	}

	void add(LoopCounts other) {
		turns += other.turns;
		nanos += other.nanos;
		dividedNanos += other.dividedNanos;
		aloneNanos += other.aloneNanos;
		rounds += other.rounds;

		for (int i = 0; i < forecastNanos.length; i++) {
			forecastNanos[i] += other.forecastNanos[i];
			sharedNanos[i] += other.sharedNanos[i];
		}
	}
}
