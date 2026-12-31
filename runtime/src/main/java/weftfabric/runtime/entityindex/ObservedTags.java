/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.entityindex;

import java.util.HashSet;
import java.util.Iterator;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.Entity;

/** The scoreboard tags of one entity. Same order as the HashSet it replaces, but the index hears about every change. */
public final class ObservedTags extends HashSet<String> {
	private final Entity entity;
	/** The index the entity is in, and its place there. */
	@Nullable EntityIndex index;
	long place;

	/** An entity whose tags can be observed. */
	public interface Holder {
		ObservedTags weft$tags();
	}

	public ObservedTags(Entity entity) {
		this.entity = entity;
	}

	private void changed(Object tag) {
		if (index != null) index.tagChanged(entity, this, (String) tag);
	}

	@Override
	public boolean add(String tag) {
		boolean added = super.add(tag);
		if (added) changed(tag);

		return added;
	}

	@Override
	public boolean remove(Object tag) {
		boolean removed = super.remove(tag);
		if (removed) changed(tag);

		return removed;
	}

	@Override
	public void clear() {
		Object[] all = toArray();
		super.clear();
		for (Object tag : all) changed(tag);
	}

	@Override
	public Iterator<String> iterator() {
		Iterator<String> all = super.iterator();
		return new Iterator<>() {
			private String last;

			@Override
			public boolean hasNext() {
				return all.hasNext();
			}

			@Override
			public String next() {
				return last = all.next();
			}

			@Override
			public void remove() {
				all.remove();
				changed(last);
			}
		};
	}

	@Override
	public Object clone() {
		return new HashSet<>(this);
	}
}
