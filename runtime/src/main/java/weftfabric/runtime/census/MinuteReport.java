/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/** Turns the figures of a {@link Minute} into a line of the file and into text for people. All times are per tick. */
final class MinuteReport {
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
	private static final int FUNCTIONS_IN_FILE = 20;
	private static final int FUNCTIONS_IN_TEXT = 5;

	private final Minute minute;
	private final String end;
	private final long[] ticks;

	/** The minute must have at least one tick. */
	MinuteReport(Minute minute, LocalDateTime end) {
		this.minute = minute;
		this.end = end.format(TIME);
		this.ticks = minute.sortedTicks();
	}

	/** The columns of the file with their values, in order. */
	Map<String, String> columns() {
		Map<String, String> columns = new LinkedHashMap<>();
		columns.put("time", end);
		columns.put("seconds", Long.toString(seconds()));
		columns.put("ticks", Integer.toString(ticks.length));
		columns.put("mean_ms", ms(mean()));
		columns.put("p95_ms", ms(percentile(0.95)));
		columns.put("p99_ms", ms(percentile(0.99)));
		columns.put("max_ms", ms(percentile(1)));

		for (Part part : Part.values()) {
			if (part != Part.WAITING) columns.put(part.column + "_ms", ms(perTick(TickClock.slot(part))));
		}

		columns.put("players", Integer.toString(minute.players));

		for (Minute.EntityKind kind : Minute.EntityKind.values()) {
			columns.put(kind.name().toLowerCase(Locale.ROOT), Integer.toString(minute.entities[kind.ordinal()]));
		}

		for (int i = 0; i < Minute.LARGEST; i++) {
			columns.put("area" + (i + 1) + "_percent", percent(minute.sampledInLargest[i]));
		}

		columns.put("all_areas_percent", percent(minute.sampledInAreas));

		for (Minute.Level level : minute.levels) {
			for (LevelPart part : LevelPart.values()) {
				columns.put(level.name() + "." + part.column + "_ms", ms(perTick(TickClock.slot(level.number(), part))));
			}

			columns.put(level.name() + ".areas", areas(level));
			columns.put(level.name() + ".entities", Integer.toString(level.entities()));
			columns.put(level.name() + ".block_entities", Integer.toString(level.blockEntities()));
			columns.put(level.name() + ".chunks", Integer.toString(level.chunks()));
		}

		columns.put("top_functions", String.join(" ", functions(FUNCTIONS_IN_FILE, "=")));
		return columns;
	}

	/** The same figures for people. */
	List<String> lines() {
		List<String> lines = new ArrayList<>();
		lines.add("%d s until %s: %d ticks, %d players".formatted(seconds(), end, ticks.length, minute.players));
		lines.add("Tick: mean %s ms, 95%% within %s, 99%% within %s, longest %s".formatted(ms(mean()), ms(percentile(0.95)), ms(percentile(0.99)), ms(percentile(1))));
		List<String> inside = new ArrayList<>();
		List<String> between = new ArrayList<>();

		for (Part part : Part.values()) {
			if (part != Part.WAITING) (part.isInTick() ? inside : between).add(readable(part.column) + " " + ms(perTick(TickClock.slot(part))));
		}

		lines.add("  " + String.join(", ", inside));

		for (Minute.Level level : minute.levels) {
			List<String> parts = new ArrayList<>();
			double sum = 0;

			for (LevelPart part : LevelPart.values()) {
				double nanos = perTick(TickClock.slot(level.number(), part));
				sum += nanos;
				parts.add(readable(part.column) + " " + ms(nanos));
			}

			lines.add("  %s %s: %s".formatted(level.name(), ms(sum), String.join(", ", parts)));
			lines.add("    %d entities, %d ticking block entities, %d chunks, %s areas".formatted(level.entities(), level.blockEntities(), level.chunks(), areas(level)));
		}

		lines.add("Between ticks: " + String.join(", ", between));
		lines.add("Areas: %s%% of the tick is spent in areas, the largest take %s%%, %s%% and %s%%".formatted(percent(minute.sampledInAreas),
				percent(minute.sampledInLargest[0]), percent(minute.sampledInLargest[1]), percent(minute.sampledInLargest[2])));
		lines.add("Entities: " + Arrays.stream(Minute.EntityKind.values())
				.map(kind -> minute.entities[kind.ordinal()] + " " + readable(kind.name().toLowerCase(Locale.ROOT)))
				.collect(Collectors.joining(", ")));
		lines.add("Slowest functions: " + (minute.functions.isEmpty() ? "none" : String.join(", ", functions(FUNCTIONS_IN_TEXT, " "))));
		return lines;
	}

	private long seconds() {
		return Math.round(minute.nanos / 1e9);
	}

	private double mean() {
		return (double) Arrays.stream(ticks).sum() / ticks.length;
	}

	/** The duration that this share of the ticks does not exceed. */
	private long percentile(double share) {
		return ticks[(int) Math.ceil(share * ticks.length) - 1];
	}

	private double perTick(int slot) {
		return slot < minute.slots.length ? (double) minute.slots[slot] / ticks.length : 0;
	}

	private String areas(Minute.Level level) {
		return String.format(Locale.ROOT, "%.1f", minute.meanAreas(level.number()));
	}

	private List<String> functions(int limit, String separator) {
		return minute.functions.object2LongEntrySet().stream()
				.sorted(Comparator.comparingLong(entry -> -entry.getLongValue()))
				.limit(limit)
				.map(entry -> entry.getKey() + separator + ms((double) entry.getLongValue() / ticks.length))
				.toList();
	}

	private String percent(long sampledNanos) {
		return String.format(Locale.ROOT, "%.1f", minute.sampled == 0 ? 0 : 100.0 * sampledNanos / minute.sampled);
	}

	private static String readable(String column) {
		return column.replace('_', ' ');
	}

	private static String ms(double nanos) {
		return String.format(Locale.ROOT, "%.3f", nanos / 1e6);
	}
}
