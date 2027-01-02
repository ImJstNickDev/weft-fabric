/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;

/**
 * What one area has put into a table of its level or taken out of it since the last rest. The table itself stays as it is
 * until all stand, so the area looks in here first. Nobody else knows about it.
 *
 * @param <M> the table
 * @param <V> what is in it
 */
class OwnChanges<M, V> {
	/** Whom everybody asks: the object of the game that has the table, or the one that took its place. */
	final Object table;
	/** By number. Null stands for something that was taken out. */
	private final Long2ObjectOpenHashMap<V> entries = new Long2ObjectOpenHashMap<>();
	private final List<Consumer<M>> steps = new ArrayList<>();
	/** The table as vanilla would have it now. Only made when somebody goes through all of it. */
	private @Nullable M whole;

	OwnChanges(Object table) {
		this.table = table;
	}

	/** Whether the answer for this number is {@link #get} and not what the table says. */
	final boolean knows(long number) {
		return entries.containsKey(number);
	}

	final @Nullable V get(long number) {
		return entries.get(number);
	}

	/** Everything that is {@linkplain #knows known}, in no order. */
	final LongSet numbers() {
		return entries.keySet();
	}

	/**
	 * Notes a change.
	 *
	 * @param value null if something is taken out
	 * @param step the same change for the table or a copy of it
	 */
	final void change(long number, @Nullable V value, Consumer<M> step) {
		entries.put(number, value);
		steps.add(step);
		if (whole != null) step.accept(whole);
	}

	/**
	 * The table with the changes of this area, in the order that vanilla would give it: a copy on which the same steps are made.
	 * It follows all later changes.
	 *
	 * @param copy makes an exact copy of the table
	 */
	final M whole(Supplier<M> copy) {
		if (whole == null) {
			whole = copy.get();
			for (Consumer<M> step : steps) step.accept(whole);
		}

		return whole;
	}
}
