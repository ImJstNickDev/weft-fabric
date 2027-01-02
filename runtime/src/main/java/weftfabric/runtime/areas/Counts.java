/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.jetbrains.annotations.Nullable;

/** Everything that was counted in some time. A kind is the type of an entity, or the name of a loop of chunks. */
final class Counts {
	/** How many of the dearest areas are told apart. */
	static final int RANKS = 8;

	/** Turns that had to be alone. */
	record AloneTurns(Reason reason, Object kind) { }

	static final class AloneCount {
		long turns;
		/** In how many of them something left the area that the nets and exits saw. */
		long crossings;
	}

	/** Something that left the area. The reason is why the turn was alone, null if no question had announced it. */
	record Departure(Crossing crossing, @Nullable Reason announcedBy, Object kind) { }

	static final class DepartureCount {
		private static final int STACKS = 3;

		long times;
		long intoOtherLevel;
		/** In blocks, for those in the same level. */
		int nearest = Integer.MAX_VALUE, farthest;
		/** The first few. */
		final List<List<StackTraceElement>> stacks = new ArrayList<>(STACKS);

		boolean needsStack() {
			return stacks.size() < STACKS;
		}

		private void add(DepartureCount other) {
			times += other.times;
			intoOtherLevel += other.intoOtherLevel;
			nearest = Math.min(nearest, other.nearest);
			farthest = Math.max(farthest, other.farthest);
			other.stacks.stream().limit(STACKS - stacks.size()).forEach(stacks::add);
		}
	}

	static final class KindCount {
		long turns, nanos;
	}

	static final class LevelCount {
		/** Added up over the measured ticks. */
		long areas, chunks, players;
		/** How often the areas had to be searched again, and how often of these in the middle of a loop. */
		long searches, searchesInLoop;
	}

	long ticks;
	long samples;
	/** From here on only of the measured ticks. */
	long tickNanos;
	final LoopCounts entities = new LoopCounts(), chunks = new LoopCounts();
	/** The dearest area of each tick, the second one, and so on. */
	final long[] rankNanos = new long[RANKS];
	long areaNanos;
	final Map<Object, KindCount> kinds = new HashMap<>();

	/** From here on of all ticks. */
	final Map<AloneTurns, AloneCount> alone = new HashMap<>();
	final Map<Departure, DepartureCount> departures = new HashMap<>();
	final Map<String, LevelCount> levels = new TreeMap<>();
	/** What the areas did if they run side by side. Nothing of the above is known then except for the ticks and the levels. */
	final RunCounts entityRuns = new RunCounts(), chunkRuns = new RunCounts();

	void addSample(long duration, long[] dearestAreas) {
		samples++;
		tickNanos += duration;

		for (int i = 0; i < dearestAreas.length; i++) {
			areaNanos += dearestAreas[i];
			if (i < RANKS) rankNanos[i] += dearestAreas[i];
		}
	}

	void addKind(Object kind, long duration) {
		KindCount count = kinds.computeIfAbsent(kind, key -> new KindCount());
		count.turns++;
		count.nanos += duration;
	}

	void addAlone(Reason reason, Object kind, boolean hasCrossed) {
		AloneCount count = alone.computeIfAbsent(new AloneTurns(reason, kind), key -> new AloneCount());
		count.turns++;
		if (hasCrossed) count.crossings++;
	}

	DepartureCount departure(Crossing crossing, @Nullable Reason announcedBy, Object kind) {
		return departures.computeIfAbsent(new Departure(crossing, announcedBy, kind), key -> new DepartureCount());
	}

	LevelCount level(String name) {
		return levels.computeIfAbsent(name, key -> new LevelCount());
	}

	void add(Counts other) {
		ticks += other.ticks;
		samples += other.samples;
		tickNanos += other.tickNanos;
		entities.add(other.entities);
		chunks.add(other.chunks);
		areaNanos += other.areaNanos;
		for (int i = 0; i < RANKS; i++) rankNanos[i] += other.rankNanos[i];

		other.kinds.forEach((kind, more) -> {
			KindCount count = kinds.computeIfAbsent(kind, key -> new KindCount());
			count.turns += more.turns;
			count.nanos += more.nanos;
		});
		other.alone.forEach((turns, more) -> {
			AloneCount count = alone.computeIfAbsent(turns, key -> new AloneCount());
			count.turns += more.turns;
			count.crossings += more.crossings;
		});
		other.departures.forEach((departure, more) -> departures.computeIfAbsent(departure, key -> new DepartureCount()).add(more));
		other.levels.forEach((name, more) -> {
			LevelCount count = level(name);
			count.areas += more.areas;
			count.chunks += more.chunks;
			count.players += more.players;
			count.searches += more.searches;
			count.searchesInLoop += more.searchesInLoop;
		});
		entityRuns.add(other.entityRuns);
		chunkRuns.add(other.chunkRuns);
	}
}
