/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import it.unimi.dsi.fastutil.longs.AbstractLongSortedSet;
import it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import it.unimi.dsi.fastutil.longs.LongBidirectionalIterator;
import it.unimi.dsi.fastutil.longs.LongComparator;
import it.unimi.dsi.fastutil.longs.LongSortedSet;
import org.jetbrains.annotations.Nullable;

/**
 * Takes the place of {@code EntitySectionStorage.sectionIds}: the places where entities are, in their order. Searches in a wide
 * box go through it. At rest it only passes everything on to the table of the game.
 */
public final class SectionIds extends AbstractLongSortedSet {
	private final LongSortedSet table;

	SectionIds(LongSortedSet table) {
		this.table = table;
	}

	/** What the game gets instead of its table. */
	public static LongSortedSet of(LongSortedSet table) {
		return Areas.FORM == null ? table : new SectionIds(table);
	}

	private @Nullable OwnChanges<LongSortedSet, Boolean> own() {
		return Notes.ownIn(this);
	}

	/** The table, or what it looks like for an area that has changed something. Its order says nothing about who came first. */
	private LongSortedSet whole() {
		OwnChanges<LongSortedSet, Boolean> own = own();
		return own == null ? table : own.whole(() -> new LongAVLTreeSet(table));
	}

	private void note(Notes notes, long section, @Nullable Boolean isThere) {
		OwnChanges<LongSortedSet, Boolean> own = own();
		if (own == null) own = new OwnChanges<>(this);
		own.change(section, isThere, isThere == null ? set -> set.remove(section) : set -> set.add(section));
		notes.add(isThere == null ? () -> table.remove(section) : () -> table.add(section), own);
	}

	@Override
	public boolean add(long section) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.add(section);
		if (contains(section)) return false;

		note(notes, section, true);
		return true;
	}

	@Override
	public boolean remove(long section) {
		Notes notes = Notes.ofTurn();
		if (notes == null) return table.remove(section);
		if (!contains(section)) return false;

		note(notes, section, null);
		return true;
	}

	@Override
	public boolean contains(long section) {
		OwnChanges<LongSortedSet, Boolean> own = own();
		return own != null && own.knows(section) ? own.get(section) != null : table.contains(section);
	}

	@Override
	public int size() {
		return whole().size();
	}

	@Override
	public LongBidirectionalIterator iterator() {
		return whole().iterator();
	}

	@Override
	public LongBidirectionalIterator iterator(long from) {
		return whole().iterator(from);
	}

	/** A search in a wide box asks for one slice of the level after the other. So only that slice is copied, and only if need be. */
	@Override
	public LongSortedSet subSet(long from, long to) {
		LongSortedSet slice = table.subSet(from, to);
		OwnChanges<LongSortedSet, Boolean> own = own();
		if (own == null) return slice;

		LongSortedSet copy = null;

		for (long section : own.numbers()) {
			if (section < from || section >= to) continue;
			if (copy == null) copy = new LongAVLTreeSet(slice);

			if (own.get(section) == null) {
				copy.remove(section);
			} else {
				copy.add(section);
			}
		}

		return copy == null ? slice : copy;
	}

	@Override
	public LongSortedSet headSet(long to) {
		return whole().headSet(to);
	}

	@Override
	public LongSortedSet tailSet(long from) {
		return whole().tailSet(from);
	}

	@Override
	public @Nullable LongComparator comparator() {
		return table.comparator();
	}

	@Override
	public long firstLong() {
		return whole().firstLong();
	}

	@Override
	public long lastLong() {
		return whole().lastLong();
	}
}
