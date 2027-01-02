/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongFunction;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.jetbrains.annotations.Nullable;

/**
 * Keeps the list of the chunks that the game would otherwise collect in every tick.
 *
 * <p>The game goes through a hash map of its own. This one gets the same keys in the same order, and all maps of the library
 * put equal keys in equal places, so the list has the order of the game.
 */
public final class ChunkTable<C> {
	private final Long2ObjectOpenHashMap<Place<C>> places = new Long2ObjectOpenHashMap<>();
	private final ObjectArrayList<C> chunks = new ObjectArrayList<>();
	/** Chunks of the list whose place is gone. */
	private final List<C> lost = new ArrayList<>();
	private boolean isStale;
	/** Chunks that are not ready yet. Nobody tells us when they are, so each update looks again. */
	private final List<Place<C>> waiting = new ArrayList<>();

	private static final class Place<C> {
		final long pos;
		/** How many reasons there are to have the chunk in the list. */
		int reasons;
		@Nullable C chunk;
		/** What the list has. */
		@Nullable C listed;

		Place(long pos) {
			this.pos = pos;
		}
	}

	public boolean contains(long pos) {
		return places.containsKey(pos);
	}

	/** Also makes the place if there is none. */
	public void set(long pos, int reasons) {
		Place<C> place = places.get(pos);

		if (place == null) {
			places.put(pos, place = new Place<>(pos));
			isStale = true; // the others may have moved in the map
		}

		change(place, reasons);
	}

	/** Does nothing without a place. */
	public void add(long pos, int reasons) {
		Place<C> place = places.get(pos);
		if (place != null) change(place, place.reasons + reasons);
	}

	private void change(Place<C> place, int reasons) {
		if (place.reasons > 0 != reasons > 0) isStale = true;
		place.reasons = reasons;
	}

	public void remove(long pos) {
		Place<C> place = places.remove(pos);
		if (place == null) return;
		if (place.listed != null) lost.add(place.listed);
		isStale = true;
	}

	/** The chunk at this position may not be ready any more. */
	public void forget(long pos) {
		Place<C> place = places.get(pos);
		if (place == null || place.chunk == null) return;
		place.chunk = null;
		isStale = true;
	}

	/** True if the list was right at the last update, but may not be any more. */
	public boolean isStale() {
		return isStale;
	}

	public boolean isReady(long pos, C chunk) {
		Place<C> place = places.get(pos);
		return place != null && place.reasons > 0 && place.chunk == chunk;
	}

	/**
	 * Returns the list. It belongs to this table and changes with the next update.
	 *
	 * @param find returns the chunk at a position if it is ready
	 */
	public List<C> update(LongFunction<@Nullable C> find, Consumer<C> joined, Consumer<C> left) {
		if (!isStale && !isAnyReady(find)) return chunks;

		isStale = false;
		waiting.clear();
		chunks.clear();
		lost.forEach(left);
		lost.clear();

		for (Place<C> place : places.values()) {
			C now = null;

			if (place.reasons > 0) {
				if (place.chunk == null) place.chunk = find.apply(place.pos);
				now = place.chunk;
				if (now == null) waiting.add(place);
			}

			if (now != place.listed) {
				if (place.listed != null) left.accept(place.listed);
				if (now != null) joined.accept(now);
				place.listed = now;
			}

			if (now != null) chunks.add(now);
		}

		return chunks;
	}

	private boolean isAnyReady(LongFunction<@Nullable C> find) {
		for (Place<C> place : waiting) {
			if (find.apply(place.pos) != null) return true;
		}

		return false;
	}
}
