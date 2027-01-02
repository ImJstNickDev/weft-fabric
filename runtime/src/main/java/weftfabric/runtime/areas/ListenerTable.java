/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import org.jetbrains.annotations.Nullable;

/**
 * Takes the place of the map in Lithium's {@code GameEventDispatcherStorage}: the chunks in which somebody listens to vibrations.
 * Every step of every mob asks it for the chunks around, but it only changes when the first listener comes into a chunk or the
 * last one leaves. So each change makes a new table, and whoever asks needs no lock.
 *
 * @param <V> the listeners of a chunk, which belong to its area
 */
public final class ListenerTable<V> extends Long2ReferenceOpenHashMap<V> {
	/** Never changed once it is here. */
	private volatile Long2ReferenceOpenHashMap<V> table;

	ListenerTable(Long2ReferenceOpenHashMap<V> table) {
		super(0);
		this.table = table.clone();
	}

	/** What Lithium gets instead of its table. */
	public static <V> Long2ReferenceOpenHashMap<V> of(Long2ReferenceOpenHashMap<V> table) {
		return Areas.FORM == null ? table : new ListenerTable<>(table);
	}

	@Override
	public @Nullable V get(long chunk) {
		return table.get(chunk);
	}

	@Override
	public synchronized @Nullable V put(long chunk, V listeners) {
		Long2ReferenceOpenHashMap<V> changed = table.clone();
		V before = changed.put(chunk, listeners);
		table = changed;
		return before;
	}

	/** Called for every chunk that is unloaded, and hardly any of them is in here. */
	@Override
	public synchronized @Nullable V remove(long chunk) {
		if (!table.containsKey(chunk)) return null;

		Long2ReferenceOpenHashMap<V> changed = table.clone();
		V before = changed.remove(chunk);
		table = changed;
		return before;
	}

	@Override
	public int size() {
		return table.size();
	}
}
