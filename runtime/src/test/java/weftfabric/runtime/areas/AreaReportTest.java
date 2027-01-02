/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class AreaReportTest {
	private static final long MS = 1_000_000;

	private static String report(Counts counts) {
		return String.join("\n", new AreaReport(counts).lines());
	}

	/** Two areas with 6 and 3 ms, and an alone turn of 1 ms in the middle of the second one. */
	private static Counts oneTick() {
		Counts counts = new Counts();
		Sample sample = new Sample(counts);
		Area first = new Area(), second = new Area();
		sample.add(first, "cow", false, 6 * MS);
		sample.add(second, "cow", false, 1 * MS);
		sample.add(second, "player", true, 1 * MS);
		sample.add(second, "pig", false, 1 * MS);
		sample.endFork(counts.entities, true);
		sample.add(first, "chunk", false, 2 * MS);
		sample.endFork(counts.chunks, false);
		sample.endTick(20 * MS + 1_000_000_000);
		counts.addAlone(Reason.PLAYER, "player", false);
		counts.ticks = 1;
		return counts;
	}

	@Test
	void measuresLoopsAndAreas() {
		Counts counts = oneTick();
		assertEquals(4, counts.entities.turns);
		assertEquals(9 * MS, counts.entities.nanos);
		assertEquals(1 * MS, counts.entities.aloneNanos);
		assertEquals(2, counts.entities.rounds);
		assertEquals(2 * MS, counts.chunks.nanos);
		assertEquals(0, counts.chunks.dividedNanos); // this level has one area
		assertEquals(8 * MS, counts.rankNanos[0]);
		assertEquals(3 * MS, counts.rankNanos[1]);
		assertEquals(7 * MS, counts.kinds.get("cow").nanos);
		// 6 beside 1, then 1 alone, then 1, and twice the price of a round
		assertEquals(8 * MS + 2 * Forecast.ROUND_NANOS, counts.entities.forecastNanos[0]);
	}

	@Test
	void periodsCanBeAddedUp() {
		Counts sum = new Counts();
		sum.add(oneTick());
		sum.add(oneTick());
		assertEquals(2, sum.ticks);
		assertEquals(2, sum.samples);
		assertEquals(18 * MS, sum.entities.nanos);
		assertEquals(14 * MS, sum.kinds.get("cow").nanos);
		assertEquals(2, sum.alone.get(new Counts.AloneTurns(Reason.PLAYER, "player")).turns);
		assertTrue(report(sum).contains("Turns that would be alone: 1.00 in a tick, 0.00 of them without a player"));
	}

	@Test
	void unannouncedDeparturesAreListedApart() {
		Counts counts = oneTick();
		assertEquals(8, report(counts).lines().filter(line -> line.endsWith(": none")).count());

		Counts.DepartureCount silent = counts.departure(Crossing.BLOCK, null, "cow");
		silent.times = 3;
		silent.nearest = 70;
		silent.farthest = 90;
		silent.stacks.add(List.of(new StackTraceElement("Cow", "trample", null, -1)));
		silent.stacks.add(List.of(new StackTraceElement("Cow", "trample", null, -1)));
		Counts.DepartureCount known = counts.departure(Crossing.KILL, Reason.KILLING, "pig");
		known.times = 1;
		known.stacks.add(List.of(new StackTraceElement("Pig", "bite", null, -1)));

		String report = report(counts);
		String unannounced = report.substring(report.indexOf("that no question had announced"), report.indexOf("in a turn that would be alone"));
		assertTrue(unannounced.contains("3 times  cow changes a block (BLOCK), 70 to 90 blocks away"));
		assertFalse(unannounced.contains("pig"));
		assertTrue(report.contains("1 times  pig a player gets a kill (KILL), alone as KILLING"));
		assertEquals(List.of("cow changes a block (BLOCK)", "    Cow.trample(Unknown Source)"), new AreaReport(counts).stacks(false)); // one stack, although it came twice
		assertEquals(List.of("pig a player gets a kill (KILL), alone as KILLING", "    Pig.bite(Unknown Source)"), new AreaReport(counts).stacks(true));
	}

	@Test
	void keepsTheFirstStacksWhenPeriodsAreAdded() {
		Counts sum = new Counts();

		for (int minute = 0; minute < 3; minute++) {
			Counts counts = new Counts();
			Counts.DepartureCount count = counts.departure(Crossing.TASK, null, "cow");
			count.times = 5;
			for (int i = 0; i < 2; i++) count.stacks.add(List.of(new StackTraceElement("Cow", "call" + minute + i, null, -1)));
			sum.add(counts);
		}

		Counts.DepartureCount count = sum.departure(Crossing.TASK, null, "cow");
		assertEquals(15, count.times);
		assertEquals(List.of("call00", "call01", "call10"), count.stacks.stream().map(stack -> stack.getFirst().getMethodName()).toList());
	}
}
