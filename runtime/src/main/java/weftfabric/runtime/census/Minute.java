/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;

/** What was measured in about one minute. The server thread fills it and then hands it over for good. */
final class Minute {
	static final int LARGEST = 3;

	/** One dimension at the end of the minute. */
	record Level(int number, String name, int entities, int blockEntities, int chunks) { }

	enum EntityKind {
		MONSTERS, ANIMALS, VILLAGERS, ITEMS, OTHER_ENTITIES
	}

	private long[] ticks = new long[1300];
	private int tickCount;
	/** Nanoseconds per data pack function, only those that no other function called. */
	final Object2LongOpenHashMap<Object> functions = new Object2LongOpenHashMap<>();

	// nanoseconds of the sampled ticks: in full, inside areas, inside the largest areas of each tick
	long sampled;
	long sampledInAreas;
	final long[] sampledInLargest = new long[LARGEST];
	private int samples;
	private int[] areas = new int[4];

	// known at the end
	long nanos;
	/** See {@link TickClock#takeSlots}. */
	long[] slots;
	int players;
	/** Entities of all dimensions per {@link EntityKind}. Players are not among them. */
	final int[] entities = new int[EntityKind.values().length];
	final List<Level> levels = new ArrayList<>();

	void addTick(long duration) {
		if (tickCount == ticks.length) ticks = Arrays.copyOf(ticks, tickCount * 2);
		ticks[tickCount++] = duration;
	}

	void addSample(long duration, AreaMap map, Long2LongOpenHashMap nanosOfCell) {
		long[] nanosOfArea = new long[Math.max(map.count(), LARGEST)];

		for (Long2LongMap.Entry entry : nanosOfCell.long2LongEntrySet()) {
			int area = map.areaOf(entry.getLongKey());
			if (area >= 0) nanosOfArea[area] += entry.getLongValue();
		}

		for (int area = 0; area < map.count(); area++) {
			int level = map.levelOf(area);
			if (level >= areas.length) areas = Arrays.copyOf(areas, level * 2);
			areas[level]++;
		}

		sampled += duration;
		sampledInAreas += Arrays.stream(nanosOfArea).sum();
		Arrays.sort(nanosOfArea);

		for (int i = 0; i < LARGEST; i++) {
			sampledInLargest[i] += nanosOfArea[nanosOfArea.length - 1 - i];
		}

		samples++;
	}

	double meanAreas(int level) {
		return samples == 0 || level >= areas.length ? 0 : (double) areas[level] / samples;
	}

	int tickCount() {
		return tickCount;
	}

	/** The duration of all ticks, shortest first. */
	long[] sortedTicks() {
		long[] sorted = Arrays.copyOf(ticks, tickCount);
		Arrays.sort(sorted);
		return sorted;
	}
}
