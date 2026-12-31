/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.itemcriteria;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.CriterionTriggerInstance;
import net.minecraft.server.PlayerAdvancements;

/**
 * The open criteria of one player for a trigger that is about one item or one recipe, in the order of the HashSet that
 * vanilla uses.
 *
 * <p>Vanilla asks each of them whenever a slot changes, and data packs add thousands. Here only those are asked that name
 * this item or recipe, and those that name none.
 *
 * <p>The idea of a table by item comes from Weft (weft/entity/ItemCriteria.java, GPL-3.0).
 */
public final class KeyedListeners<T extends CriterionTriggerInstance> extends HashSet<CriterionTrigger.Listener<T>> {
	private static final String FEATURE = "item-criteria";
	public static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	/** Stands for an empty slot. */
	public static final Object NOTHING = new Object();
	private static volatile int tagVersion;

	/** A trigger whose criteria can only be met by certain items or recipes. */
	public interface Keyed<T extends CriterionTriggerInstance> {
		/** The items or recipes that can meet the criterion, or null if that does not depend on one of them. */
		@Nullable Collection<?> weft$keysOf(T criterion);
	}

	/**
	 * Remembers what the running trigger is about, or null if none of ours runs. Belongs to the player, so players on
	 * different threads do not meet.
	 */
	public interface Asking {
		@Nullable Object weft$key();

		void weft$setKey(@Nullable Object key);
	}

	/** A criterion with its place in the order of the set. */
	private record Placed<T extends CriterionTriggerInstance>(int place, CriterionTrigger.Listener<T> listener) { }

	private final Asking owner;
	private final Keyed<T> trigger;
	private final Map<Object, List<Placed<T>>> byKey = new HashMap<>();
	private final List<Placed<T>> always = new ArrayList<>();
	private boolean modified = true;
	private int seenTagVersion;
	/** Only for verify mode: what would have been asked. */
	private @Nullable Set<Object> asked;

	public KeyedListeners(PlayerAdvancements owner, Keyed<T> trigger) {
		this.owner = (Asking) owner;
		this.trigger = trigger;
	}

	/** After a reload an item tag can have other items. */
	public static void tagsChanged() {
		tagVersion++;
	}

	/** Runs a trigger that is about {@code key}. */
	public static void about(Object key, PlayerAdvancements player, Runnable trigger) {
		Asking asking = (Asking) player;
		Object before = asking.weft$key();
		asking.weft$setKey(key);

		try {
			trigger.run();
		} finally {
			asking.weft$setKey(before);
		}
	}

	/** The criteria to ask now. Called once per trigger, before the first one is asked. */
	public Iterator<CriterionTrigger.Listener<T>> toAsk() {
		asked = null;
		Object key = owner.weft$key();
		if (key == null) return super.iterator();
		if (modified || seenTagVersion != tagVersion) refresh();

		List<CriterionTrigger.Listener<T>> possible = merge(byKey.getOrDefault(key, List.of()));
		if (VERIFY == null) return possible.iterator();

		VERIFY.countComparison();
		asked = Collections.newSetFromMap(new IdentityHashMap<>());
		asked.addAll(possible);
		return super.iterator();
	}

	/** Called for every criterion that is met. */
	public void met(Object listener) {
		if (asked != null && !asked.contains(listener)) VERIFY.report(() -> "left out " + listener + " for " + owner.weft$key());
	}

	/** Both lists are in the order of the set. */
	private List<CriterionTrigger.Listener<T>> merge(List<Placed<T>> keyed) {
		List<CriterionTrigger.Listener<T>> merged = new ArrayList<>(keyed.size() + always.size());
		int next = 0;

		for (Placed<T> each : always) {
			while (next < keyed.size() && keyed.get(next).place < each.place) merged.add(keyed.get(next++).listener);
			merged.add(each.listener);
		}

		while (next < keyed.size()) merged.add(keyed.get(next++).listener);
		return merged;
	}

	private void refresh() {
		seenTagVersion = tagVersion;
		byKey.clear();
		always.clear();
		int place = 0;

		for (Iterator<CriterionTrigger.Listener<T>> all = super.iterator(); all.hasNext();) {
			Placed<T> placed = new Placed<>(place++, all.next());
			Collection<?> keys = trigger.weft$keysOf(placed.listener.trigger());

			if (keys == null) {
				always.add(placed);
			} else {
				for (Object key : new HashSet<>(keys)) byKey.computeIfAbsent(key, any -> new ArrayList<>(2)).add(placed);
			}
		}

		modified = false;
	}

	@Override
	public boolean add(CriterionTrigger.Listener<T> listener) {
		boolean added = super.add(listener);
		modified |= added;
		return added;
	}

	/** Removing one does not change the order of the others. */
	@Override
	@SuppressWarnings("unchecked")
	public boolean remove(Object listener) {
		if (!super.remove(listener)) return false;
		if (modified || seenTagVersion != tagVersion) return true;

		Collection<?> keys = trigger.weft$keysOf(((CriterionTrigger.Listener<T>) listener).trigger());

		if (keys == null) {
			always.removeIf(placed -> placed.listener.equals(listener));
		} else {
			for (Object key : keys) {
				List<Placed<T>> keyed = byKey.get(key);
				if (keyed != null) keyed.removeIf(placed -> placed.listener.equals(listener));
			}
		}

		return true;
	}

	@Override
	public void clear() {
		super.clear();
		modified = true;
	}

	/** For everybody else. The caller may remove elements through it. */
	@Override
	public Iterator<CriterionTrigger.Listener<T>> iterator() {
		modified = true;
		return super.iterator();
	}
}
