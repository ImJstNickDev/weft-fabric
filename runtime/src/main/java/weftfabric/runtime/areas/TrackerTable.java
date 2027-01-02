/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Consumer;

import it.unimi.dsi.fastutil.ints.AbstractInt2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import org.jetbrains.annotations.Nullable;

/**
 * Takes the place of {@code ChunkMap.entityMap}: who sees which entity, by the number of the entity. At rest it only passes
 * everything on to the table of the game.
 *
 * @param <V> {@code ChunkMap.TrackedEntity}
 */
public final class TrackerTable<V> extends AbstractInt2ObjectMap<V> {
	private final Int2ObjectMap<V> table;

	TrackerTable(Int2ObjectMap<V> table) {
		this.table = table;
	}

	/** What the game gets instead of its table. */
	public static <V> Int2ObjectMap<V> of(Int2ObjectMap<V> table) {
		return Areas.FORM == null ? table : new TrackerTable<>(table);
	}

	private @Nullable OwnChanges<Int2ObjectMap<V>, V> own() {
		return Notes.ownIn(this);
	}

	/** What is to be gone through: the table, or what it looks like for an area that has changed something. */
	private Int2ObjectMap<V> whole() {
		OwnChanges<Int2ObjectMap<V>, V> own = own();
		return own == null ? table : own.whole(() -> table instanceof Int2ObjectOpenHashMap<V> exact ? exact.clone() : new Int2ObjectOpenHashMap<>(table));
	}

	private void note(Notes notes, int entity, @Nullable V value, Consumer<Int2ObjectMap<V>> step) {
		OwnChanges<Int2ObjectMap<V>, V> own = own();
		if (own == null) own = new OwnChanges<>(this);
		own.change(entity, value, step);
		notes.add(() -> step.accept(table), own);
	}

	@Override
	public @Nullable V get(int entity) {
		OwnChanges<Int2ObjectMap<V>, V> own = own();
		return own != null && own.knows(entity) ? own.get(entity) : table.get(entity);
	}

	@Override
	public boolean containsKey(int entity) {
		return get(entity) != null;
	}

	@Override
	public @Nullable V put(int entity, V value) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.put(entity, value);

		V before = get(entity);
		note(notes, entity, value, map -> map.put(entity, value));
		return before;
	}

	@Override
	public @Nullable V remove(int entity) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.remove(entity);

		V before = get(entity);
		if (before != null) note(notes, entity, null, map -> map.remove(entity));
		return before;
	}

	@Override
	public int size() {
		return whole().size();
	}

	@Override
	public ObjectSet<Entry<V>> int2ObjectEntrySet() {
		return whole().int2ObjectEntrySet();
	}

	@Override
	public IntSet keySet() {
		return whole().keySet();
	}

	@Override
	public ObjectCollection<V> values() {
		return whole().values();
	}
}
