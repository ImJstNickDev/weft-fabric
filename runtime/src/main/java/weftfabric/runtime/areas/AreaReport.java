/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

import net.minecraft.world.entity.EntityType;

/** Writes the counts in readable form. Nothing of a player is in them: no names and no places. */
final class AreaReport {
	private static final int KINDS = 25;

	private final Counts counts;

	AreaReport(Counts counts) {
		this.counts = counts;
	}

	List<String> lines() {
		List<String> lines = new ArrayList<>();
		addTick(lines);
		addAreas(lines);
		addAlone(lines);
		addEstimate(lines);
		addKinds(lines);
		addDepartures(lines, "Left the area in a turn that no question had announced", departure -> departure.announcedBy() == null);
		addDepartures(lines, "Left the area in a turn that would be alone", departure -> departure.announcedBy() != null);
		return lines;
	}

	private void addTick(List<String> lines) {
		lines.add(text("%d ticks, %d of them measured", counts.ticks, counts.samples));
		lines.add("");
		lines.add(text("The tick takes %.1f ms.", perSample(counts.tickNanos)));
		lines.add(text("  %5.1f ms entities, %.0f turns", perSample(counts.entities.nanos), perSampleCount(counts.entities.turns)));
		lines.add(text("  %5.1f ms spawning and random ticks, %.0f turns", perSample(counts.chunks.nanos), perSampleCount(counts.chunks.turns)));
		lines.add(text("  %5.1f ms of both in levels with several areas", perSample(counts.entities.dividedNanos + counts.chunks.dividedNanos)));
	}

	private void addAreas(List<String> lines) {
		lines.add("");
		lines.add("Areas                            areas   players   chunks   changed per minute   of it in the middle of a loop");

		counts.levels.forEach((name, level) -> {
			double minutes = counts.ticks / 1200.0;
			lines.add(text("  %-28s %7.1f %9.1f %8.0f %20.1f %31.2f", name, perSampleCount(level.areas), perSampleCount(level.players), perSampleCount(level.chunks), level.searches / minutes, level.searchesInLoop / minutes));
		});

		if (counts.areaNanos == 0) return;

		String shares = Arrays.stream(counts.rankNanos).filter(nanos -> nanos > 0).mapToObj(nanos -> text(" %.1f%%", share(nanos))).collect(Collectors.joining());
		lines.add("  The dearest ones, as a share of the tick:" + shares);
		lines.add(text("  All together: %.1f%% of the tick, %.1f times the dearest one", share(counts.areaNanos), (double) counts.areaNanos / counts.rankNanos[0]));
	}

	private void addAlone(List<String> lines) {
		long all = counts.alone.values().stream().mapToLong(count -> count.turns).sum();
		long players = sumAlone(Reason.PLAYER, count -> count.turns);
		lines.add("");
		lines.add(text("Turns that would be alone: %.2f in a tick, %.2f of them without a player", perTick(all), perTick(all - players)));

		for (Reason reason : Reason.values()) {
			long turns = sumAlone(reason, count -> count.turns);
			if (turns == 0) continue;

			lines.add(text("  %7.3f %s (%s). In %.0f%% of them something left the area.", perTick(turns), reason.text, reason, 100.0 * sumAlone(reason, count -> count.crossings) / turns));
			lines.add("          " + counts.alone.entrySet().stream().filter(entry -> entry.getKey().reason() == reason)
					.sorted(dearestFirst(count -> count.turns)).limit(8)
					.map(entry -> text("%s %.3f", name(entry.getKey().kind()), perTick(entry.getValue().turns))).collect(Collectors.joining(", ")));
		}
	}

	private long sumAlone(Reason reason, ToLongFunction<Counts.AloneCount> value) {
		return counts.alone.entrySet().stream().filter(entry -> entry.getKey().reason() == reason).map(Map.Entry::getValue).mapToLong(value).sum();
	}

	private void addEstimate(List<String> lines) {
		LoopCounts entities = counts.entities, chunks = counts.chunks;
		lines.add("");
		lines.add(text("With several threads the tick would take about, if they do not slow each other down (today %.1f ms)", perSample(counts.tickNanos)));

		for (int i = 0; i < Forecast.THREADS.size(); i++) {
			long saved = entities.dividedNanos + chunks.dividedNanos - entities.forecastNanos[i] - chunks.forecastNanos[i];
			lines.add(text("  %5.1f ms with %d threads, %.1f ms of it in several areas at once", perSample(counts.tickNanos - saved), Forecast.THREADS.get(i), perSample(entities.sharedNanos[i] + chunks.sharedNanos[i])));
		}

		lines.add(text("  Rounds in a tick: %.2f for the entities, %.2f for the chunks. Each one is taken as %.2f ms more.", perSampleCount(entities.rounds), perSampleCount(chunks.rounds), Forecast.ROUND_NANOS / 1e6));
		lines.add(text("  The turns that would be alone take %.2f ms.", perSample(entities.aloneNanos + chunks.aloneNanos)));
	}

	private void addKinds(List<String> lines) {
		lines.add("");
		lines.add("Who takes the time                          ms in a tick   share   turns in a tick   microseconds for each");

		counts.kinds.entrySet().stream().sorted(dearestFirst(count -> count.nanos)).limit(KINDS).forEach(entry -> {
			Counts.KindCount count = entry.getValue();
			lines.add(text("  %-42s %11.2f %6.1f%% %17.1f %23.1f", name(entry.getKey()), perSample(count.nanos), share(count.nanos), perSampleCount(count.turns), count.nanos / 1e3 / count.turns));
		});
	}

	private void addDepartures(List<String> lines, String title, Predicate<Counts.Departure> filter) {
		lines.add("");
		lines.add(title);

		for (Crossing.Kind kind : Crossing.Kind.values()) {
			List<String> found = departures(filter.and(departure -> departure.crossing().kind == kind)).stream().map(entry -> "    " + describe(entry.getKey(), entry.getValue())).toList();
			lines.add("  " + kind.text + (found.isEmpty() ? ": none" : ":"));
			lines.addAll(found);
		}
	}

	private List<Map.Entry<Counts.Departure, Counts.DepartureCount>> departures(Predicate<Counts.Departure> filter) {
		return counts.departures.entrySet().stream().filter(entry -> filter.test(entry.getKey())).sorted(dearestFirst(count -> count.times)).toList();
	}

	private String describe(Counts.Departure departure, Counts.DepartureCount count) {
		StringBuilder line = new StringBuilder(text("%7d times  ", count.times)).append(describe(departure));
		if (count.farthest > 0) line.append(count.nearest == count.farthest ? text(", %d blocks away", count.nearest) : text(", %d to %d blocks away", count.nearest, count.farthest));
		if (count.intoOtherLevel > 0) line.append(text(", %d times in another level", count.intoOtherLevel));
		return line.toString();
	}

	private static String describe(Counts.Departure departure) {
		String what = name(departure.kind()) + " " + departure.crossing().text + " (" + departure.crossing() + ")";
		return departure.announcedBy() == null ? what : what + ", alone as " + departure.announcedBy();
	}

	/**
	 * How the first ones of each kind left the area.
	 *
	 * @param wereAnnounced whether a question had known that the turn has to be alone
	 */
	List<String> stacks(boolean wereAnnounced) {
		List<String> lines = new ArrayList<>();

		for (var entry : departures(departure -> departure.announcedBy() != null == wereAnnounced)) {
			for (List<StackTraceElement> stack : entry.getValue().stacks.stream().distinct().toList()) {
				lines.add(describe(entry.getKey()));
				for (StackTraceElement frame : stack) lines.add("    " + frame);
			}
		}

		if (lines.isEmpty()) lines.add("Nothing.");
		return lines;
	}

	private static <K, V> Comparator<Map.Entry<K, V>> dearestFirst(ToLongFunction<V> value) {
		return Comparator.comparingLong((Map.Entry<K, V> entry) -> value.applyAsLong(entry.getValue())).reversed();
	}

	private static String name(Object kind) {
		return kind instanceof EntityType<?> type ? EntityType.getKey(type).toString() : kind.toString();
	}

	/** In milliseconds. */
	private double perSample(long nanos) {
		return perSampleCount(nanos) / 1e6;
	}

	private double perSampleCount(long count) {
		return counts.samples == 0 ? 0 : (double) count / counts.samples;
	}

	private double perTick(long count) {
		return (double) count / counts.ticks;
	}

	/** In percent of the tick. */
	private double share(long nanos) {
		return counts.tickNanos == 0 ? 0 : 100.0 * nanos / counts.tickNanos;
	}

	private static String text(String format, Object... values) {
		return String.format(Locale.ROOT, format, values);
	}
}
