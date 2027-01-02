/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class ForecastTest {
	/** Positive numbers are turns that may run beside other areas, negative ones are alone. */
	private static Forecast.Line line(int... milliseconds) {
		Forecast.Line line = new Forecast.Line();
		for (int duration : milliseconds) line.add(Math.abs(duration) * 1_000_000L, duration < 0);
		return line;
	}

	private static double milliseconds(Forecast forecast, int threads) {
		return (forecast.nanos(threads) - forecast.rounds * Forecast.ROUND_NANOS) / 1e6;
	}

	@Test
	void dearestAreaDecidesIfThereAreEnoughThreads() {
		Forecast forecast = new Forecast(List.of(line(4, 1), line(3), line(2)));
		assertEquals(1, forecast.rounds);
		assertEquals(5, milliseconds(forecast, 3));
		assertEquals(5, milliseconds(forecast, 2)); // 5 beside 3 + 2
		assertEquals(Forecast.ROUND_NANOS + 5_000_000, forecast.nanos(3));
	}

	@Test
	void areaStopsBeforeAnAloneTurnAndTheOthersWait() {
		// First 1 alone, then 4 beside 2, then 3 alone, then 5.
		Forecast forecast = new Forecast(List.of(line(4, -3, 5), line(-1, 2)));
		assertEquals(2, forecast.rounds);
		assertEquals(4_000_000, forecast.aloneNanos);
		assertEquals(1 + 4 + 3 + 5, milliseconds(forecast, 2));
		assertEquals(9_000_000, forecast.sharedNanos(2));
	}

	@Test
	void aloneTurnsOfARoundComeOneAfterAnother() {
		Forecast forecast = new Forecast(List.of(line(-1, -1, 2), line(-1, 2), line(-1)));
		assertEquals(1, forecast.rounds);
		assertEquals(4 + 2, milliseconds(forecast, 4));
	}

	@Test
	void nothingToShareIsNoRound() {
		Forecast forecast = new Forecast(List.of(line(-2), line(-1)));
		assertEquals(0, forecast.rounds);
		assertEquals(3, milliseconds(forecast, 4));
		assertEquals(0, new Forecast(List.of()).nanos(4));
	}
}
