/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;

/** Writes in readable form what the areas did that ran side by side. Nothing of a player is in it: no names and no places. */
final class RunReport {
	private final Counts counts;

	RunReport(Counts counts) {
		this.counts = counts;
	}

	/** Who runs the areas now, and what went wrong since the start. */
	static List<String> state() {
		List<String> lines = new ArrayList<>();
		String reason = Guard.reason();
		lines.add(reason == null ? "Areas run side by side: " + Areas.describeForm() + "." : "One thread does everything: " + reason + ".");
		lines.add(text("Faults since the start: %d unexpected (A), %d after which something may be damaged (B).", Guard.surprises(), Guard.damages()));
		return lines;
	}

	List<String> lines() {
		List<String> lines = new ArrayList<>();
		lines.add(text("%d ticks. One takes %.1f ms (%d of them were measured).", counts.ticks, counts.samples == 0 ? 0 : counts.tickNanos / 1e6 / counts.samples, counts.samples));
		addLevels(lines);
		addLoops(lines);
		addReasons(lines);
		addCalls(lines);
		return lines;
	}

	private void addLevels(List<String> lines) {
		lines.add("");
		lines.add("Levels                           areas   players   chunks");
		if (counts.samples == 0) return;

		counts.levels.forEach((name, level) -> {
			double ticks = counts.samples;
			lines.add(text("  %-28s %7.1f %9.1f %8.0f", name, level.areas / ticks, level.players / ticks, level.chunks / ticks));
		});
	}

	private void addLoops(List<String> lines) {
		lines.add("");
		lines.add("In a tick                                     entities   spawning and random ticks");
		addLine(lines, "loops that areas shared", runs -> perTick(runs.forks));
		addLine(lines, "rounds", runs -> perTick(runs.rounds));
		addLine(lines, "stops in them for turns alone", runs -> perTick(runs.stops));
		addLine(lines, "turns that were alone", runs -> perTick(runs.aloneTurns));
		addLine(lines, "late calls", runs -> perTick(runs.lateCalls()));
		addLine(lines, "changes written down for the tables", runs -> perTick(runs.notes));
		addLine(lines, "ms for the turns that were alone", runs -> perTick(runs.aloneNanos) / 1e6);
		addLine(lines, "ms for the rounds", runs -> perTick(runs.roundNanos) / 1e6);
		addLine(lines, "ms for the dearest area in them", runs -> perTick(runs.dearestNanos) / 1e6);
		addLine(lines, "ms for all areas in them, added up", runs -> perTick(runs.areaNanos) / 1e6);
		addLine(lines, "% of the rounds a thread only waited", runs -> runs.threadNanos == 0 ? 0 : 100.0 * (runs.threadNanos - runs.areaNanos) / runs.threadNanos);
	}

	private void addLine(List<String> lines, String what, ToDoubleFunction<RunCounts> value) {
		lines.add(text("  %-38s %13.2f %13.2f", what, value.applyAsDouble(counts.entityRuns), value.applyAsDouble(counts.chunkRuns)));
	}

	private void addReasons(List<String> lines) {
		lines.add("");
		lines.add("Why turns were alone, in a tick");
		long others = counts.entityRuns.aloneTurns + counts.chunkRuns.aloneTurns;

		for (Reason reason : Reason.values()) {
			long turns = counts.entityRuns.alone[reason.ordinal()] + counts.chunkRuns.alone[reason.ordinal()];
			others -= turns;
			if (turns > 0) lines.add(text("  %8.3f %s (%s)", perTick(turns), reason.text, reason));
		}

		if (others > 0) lines.add(text("  %8.3f its whole area was alone, or it had left its area before its turn", perTick(others)));
	}

	private void addCalls(List<String> lines) {
		lines.add("");
		lines.add("Calls that the server thread made in the middle of a turn: " + (counts.entityRuns.lateCalls() + counts.chunkRuns.lateCalls()));

		for (int kind = 0; kind < counts.entityRuns.calls.length; kind++) {
			long calls = counts.entityRuns.calls[kind] + counts.chunkRuns.calls[kind];
			if (calls == 0) continue;

			String what = kind < Crossing.values().length ? Crossing.values()[kind].text + " (" + Crossing.values()[kind] + ")" : "something that the engine needed for itself";
			lines.add(text("  %8d times  %s", calls, what));
		}
	}

	private double perTick(long count) {
		return counts.ticks == 0 ? 0 : (double) count / counts.ticks;
	}

	private static String text(String format, Object... values) {
		return String.format(Locale.ROOT, format, values);
	}
}
