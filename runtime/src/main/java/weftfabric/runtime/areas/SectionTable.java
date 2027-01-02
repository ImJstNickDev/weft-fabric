/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Consumer;

import it.unimi.dsi.fastutil.longs.AbstractLong2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectFunction;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.SectionPos;

/**
 * Takes the place of {@code EntitySectionStorage.sections}: which entities are where. At rest it only passes everything on to
 * the table of the game.
 *
 * @param <V> {@code EntitySection}
 */
public final class SectionTable<V> extends AbstractLong2ObjectMap<V> {
	private final Long2ObjectMap<V> table;

	SectionTable(Long2ObjectMap<V> table) {
		this.table = table;
	}

	/** What the game gets instead of its table. */
	public static <V> Long2ObjectMap<V> of(Long2ObjectMap<V> table) {
		return Areas.FORM == null ? table : new SectionTable<>(table);
	}

	private @Nullable OwnChanges<Long2ObjectMap<V>, V> own() {
		return Notes.ownIn(this);
	}

	/** What is to be gone through: the table, or what it looks like for an area that has changed something. */
	private Long2ObjectMap<V> whole() {
		OwnChanges<Long2ObjectMap<V>, V> own = own();
		return own == null ? table : own.whole(() -> table instanceof Long2ObjectOpenHashMap<V> exact ? exact.clone() : new Long2ObjectOpenHashMap<>(table));
	}

	private void note(Notes notes, long section, @Nullable V value, Consumer<Long2ObjectMap<V>> step) {
		OwnChanges<Long2ObjectMap<V>, V> own = own();
		if (own == null) own = new OwnChanges<>(this);
		own.change(section, value, step);
		notes.add(() -> step.accept(table), own);
	}

	@Override
	public @Nullable V get(long section) {
		OwnChanges<Long2ObjectMap<V>, V> own = own();
		return own != null && own.knows(section) ? own.get(section) : table.get(section);
	}

	@Override
	public boolean containsKey(long section) {
		return get(section) != null;
	}

	/**
	 * Makes a section when the first entity comes there. Nobody else can do the same at that moment if the place is on the land
	 * of the area. Otherwise two areas could end up with two objects for one place, so it waits until all stand.
	 */
	@Override
	public V computeIfAbsent(long section, Long2ObjectFunction<? extends V> make) {
		V known = get(section);
		if (known != null) return known;

		Here here = Here.get();
		if (here == null || here.isAtRest()) return table.computeIfAbsent(section, make);

		if (here.isOutside(here.level(), SectionPos.x(section), SectionPos.z(section))) {
			return here.callAtRest(() -> table.computeIfAbsent(section, make));
		}

		V made = make.get(section);
		put(section, made);
		return made;
	}

	@Override
	public @Nullable V put(long section, V value) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.put(section, value);

		V before = get(section);
		note(notes, section, value, map -> map.put(section, value));
		return before;
	}

	@Override
	public @Nullable V remove(long section) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.remove(section);

		V before = get(section);
		if (before != null) note(notes, section, null, map -> map.remove(section));
		return before;
	}

	@Override
	public int size() {
		return whole().size();
	}

	@Override
	public ObjectSet<Entry<V>> long2ObjectEntrySet() {
		return whole().long2ObjectEntrySet();
	}

	@Override
	public LongSet keySet() {
		return whole().keySet();
	}

	@Override
	public ObjectCollection<V> values() {
		return whole().values();
	}
}
