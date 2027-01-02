/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.objects.Reference2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectLinkedOpenHashMap;
import org.jetbrains.annotations.Nullable;

/** One measured tick: how long each turn took, and how long the loops would take with several threads. */
final class Sample {
	/** The turns of the loop that runs. */
	private @Nullable Area[] areas = new Area[1024];
	private Object[] kinds = new Object[1024];
	private long[] nanos = new long[1024];
	private boolean[] isAlone = new boolean[1024];
	private int turns;
	/** When the last turn of the loop ended. */
	private long lastEnd;

	/** What the counting itself took between the turns. It does not belong to the tick. */
	private long ownNanos;
	private final Reference2LongOpenHashMap<Area> areaNanos = new Reference2LongOpenHashMap<>();
	private final Counts counts;

	Sample(Counts counts) {
		this.counts = counts;
	}

	/** To be called before every turn. What the loop does between two turns counts for the second one. */
	void startTurn() {
		if (turns == 0) lastEnd = System.nanoTime();
	}

	void endTurn(@Nullable Area area, Object kind, boolean wasAlone) {
		long now = System.nanoTime();
		add(area, kind, wasAlone, now - lastEnd);
		lastEnd = now;
	}

	void add(@Nullable Area area, Object kind, boolean wasAlone, long duration) {
		if (turns == nanos.length) {
			areas = Arrays.copyOf(areas, turns * 2);
			kinds = Arrays.copyOf(kinds, turns * 2);
			nanos = Arrays.copyOf(nanos, turns * 2);
			isAlone = Arrays.copyOf(isAlone, turns * 2);
		}

		areas[turns] = area;
		kinds[turns] = kind;
		nanos[turns] = duration;
		isAlone[turns++] = wasAlone;
	}

	/**
	 * Evaluates the turns since the last call. The engine would do that much as one fork.
	 *
	 * @param isDivided whether the level has several areas. Otherwise nothing would be shared.
	 */
	void endFork(LoopCounts loop, boolean isDivided) {
		long start = System.nanoTime();
		long sum = 0;

		for (int i = 0; i < turns; i++) {
			sum += nanos[i];
			counts.addKind(kinds[i], nanos[i]);
			if (areas[i] != null) areaNanos.addTo(areas[i], nanos[i]);
		}

		loop.turns += turns;
		loop.nanos += sum;
		if (isDivided) loop.addForecast(new Forecast(lines()), sum);
		Arrays.fill(areas, 0, turns, null);
		turns = 0;
		ownNanos += System.nanoTime() - start;
	}

	private List<Forecast.Line> lines() {
		var lines = new Reference2ObjectLinkedOpenHashMap<Object, Forecast.Line>();

		for (int i = 0; i < turns; i++) {
			// A turn without land is always alone, so it does not matter that all of them share a line.
			Object owner = areas[i] == null ? this : areas[i];
			lines.computeIfAbsent(owner, key -> new Forecast.Line()).add(nanos[i], isAlone[i]);
		}

		return new ArrayList<>(lines.values());
	}

	/** Ends the tick, which took that long with everything that was counted in it. */
	void endTick(long duration) {
		counts.addSample(duration - ownNanos, Forecast.dearestFirst(areaNanos.values().longStream()));
	}
}
