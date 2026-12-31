/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import org.junit.jupiter.api.Test;

class MinuteReportTest {
	private static final long MS = 1_000_000;
	private static final LocalDateTime END = LocalDateTime.of(2026, 3, 1, 12, 30, 5);

	private final Minute minute = new Minute();
	private final TickClock clock = new TickClock();

	private Map<String, String> columns() {
		minute.nanos = 60_000 * MS;
		minute.slots = clock.takeSlots();
		minute.entities[Minute.EntityKind.VILLAGERS.ordinal()] = 15;
		minute.players = 6;
		minute.levels.add(new Minute.Level(0, "overworld", 15, 7, 800));
		return new MinuteReport(minute, END).columns();
	}

	@Test
	void ticksAreSummedUp() {
		for (int i = 1; i <= 2000; i++) minute.addTick(i * MS / 100);
		Map<String, String> columns = columns();

		assertEquals("2026-03-01T12:30:05", columns.get("time"));
		assertEquals("60", columns.get("seconds"));
		assertEquals("2000", columns.get("ticks"));
		assertEquals("10.005", columns.get("mean_ms"));
		assertEquals("19.000", columns.get("p95_ms"));
		assertEquals("19.800", columns.get("p99_ms"));
		assertEquals("20.000", columns.get("max_ms"));
	}

	@Test
	void partsAreGivenPerTick() {
		clock.change(TickClock.slot(Part.FUNCTIONS), 0);
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 6 * MS);
		clock.change(TickClock.slot(Part.WAITING), 10 * MS);
		minute.addTick(7 * MS);
		minute.addTick(3 * MS);
		Map<String, String> columns = columns();

		assertEquals("3.000", columns.get("functions_ms"));
		assertEquals("2.000", columns.get("overworld.entities_ms"));
		assertEquals("5.000", columns.get("mean_ms"));
	}

	@Test
	void areasAreSharesOfTheSampledTicks() {
		AreaMap map = new AreaMap();
		for (int x = 0; x < 5; x++) map.add(0, 100 * x, 0, 0);
		map.connect();
		Long2LongOpenHashMap nanos = new Long2LongOpenHashMap();
		for (int x = 0; x < 5; x++) nanos.put(AreaMap.cellOf(0, 100 * x, 0), x * MS);
		nanos.put(AreaMap.cellOf(0, 5000, 0), 50 * MS); // no land is loaded there

		minute.addTick(20 * MS);
		minute.addSample(20 * MS, map, nanos);
		Map<String, String> columns = columns();

		assertEquals("20.0", columns.get("area1_percent"));
		assertEquals("15.0", columns.get("area2_percent"));
		assertEquals("10.0", columns.get("area3_percent"));
		assertEquals("50.0", columns.get("all_areas_percent"));
		assertEquals("5.0", columns.get("overworld.areas"));
	}

	@Test
	void onlyTheSlowestFunctionsAreNamed() {
		for (int i = 1; i <= 30; i++) minute.functions.addTo("pack:f" + i, i * MS);
		minute.addTick(500 * MS);
		String functions = columns().get("top_functions");

		assertTrue(functions.startsWith("pack:f30=30.000 pack:f29=29.000 "), functions);
		assertEquals(20, functions.split(" ").length);
	}

	@Test
	void theTextShowsTheSameFigures() {
		minute.addTick(12 * MS);
		columns();
		String text = String.join("\n", new MinuteReport(minute, END).lines());

		assertTrue(text.contains("Tick: mean 12.000 ms"), text);
		assertTrue(text.contains("15 entities, 7 ticking block entities, 800 chunks"), text);
		assertTrue(text.contains("0 animals, 15 villagers, 0 items, 0 other entities"), text);
	}
}
