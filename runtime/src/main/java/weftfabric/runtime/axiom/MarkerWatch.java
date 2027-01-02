/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.axiom;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.google.common.collect.Iterables;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.Notes;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;

/**
 * Axiom copies the data of every marker of a level on every tick to find out what it has to send to the players. Here it
 * only gets to see the markers that appeared, moved or got other data, and the ones that are gone. The markers tell that
 * themselves, so on most ticks there is nothing to look at.
 */
public final class MarkerWatch {
	private static final String FEATURE = "axiom-markers";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/** The markers that have changed since Axiom looked. */
	private final List<Marker> touched = new ArrayList<>();
	private final Set<UUID> removed = new HashSet<>();
	private long places;

	/** What Axiom gets to see this time. */
	private List<Marker> changed = List.of();
	private Set<UUID> gone = Set.of();

	/** A level with its markers. */
	public interface Watching {
		MarkerWatch weft$markerWatch();
	}

	/** A marker that knows whether Axiom has to look at it. */
	public interface Watched {
		State weft$state();
	}

	/** What is noted about one marker. */
	public static final class State {
		/** The later a marker came into the table of all entities the higher, and 0 while it is not in there. */
		private long place;
		private boolean touched;
	}

	/** Called for every entity that comes into the table of all entities of its level, or leaves it. */
	public static void note(@Nullable Object entity, boolean isThere) {
		if (!ON || !(entity instanceof Marker marker) || !(marker.level() instanceof Watching level)) return;

		MarkerWatch watch = level.weft$markerWatch();
		State state = ((Watched) marker).weft$state();

		if (isThere) {
			state.place = ++watch.places;
			watch.touch(marker, state);
		} else {
			state.place = 0;
			watch.removed.add(marker.getUUID());
		}
	}

	/** Called when a marker has moved or got other data. In the middle of a round this waits until all areas stand. */
	public static void touch(Marker marker) {
		Notes.make(() -> noteChange(marker));
	}

	private static void noteChange(Marker marker) {
		State state = ((Watched) marker).weft$state();
		if (state != null && state.place != 0 && marker.level() instanceof Watching level) level.weft$markerWatch().touch(marker, state);
	}

	private void touch(Marker marker, State state) {
		if (state.touched) return;

		state.touched = true;
		touched.add(marker);
	}

	/** Takes the place of all entities in Axiom's loop, in the same order. */
	public Iterable<? extends Entity> changed(Iterable<Entity> all) {
		if (!ON) return all;

		changed = touched.isEmpty() ? List.of() : new ArrayList<>(touched);
		gone = removed.isEmpty() ? Set.of() : new HashSet<>(removed);
		touched.clear();
		removed.clear();

		for (Marker marker : changed) ((Watched) marker).weft$state().touched = false;

		if (!changed.isEmpty()) {
			changed.removeIf(marker -> ((Watched) marker).weft$state().place == 0);
			changed.sort(Comparator.comparingLong(marker -> ((Watched) marker).weft$state().place));
		}

		return VERIFY == null ? changed : all;
	}

	/** Takes the place of all markers Axiom knows when it looks for the ones that are gone. */
	public Set<UUID> gone(Set<UUID> known) {
		if (!ON || VERIFY != null) return known;

		if (!gone.isEmpty()) gone.retainAll(known);
		return gone;
	}

	/** @param known what Axiom remembers about the markers */
	public void update(Map<UUID, ?> known, Iterable<Entity> all, Runnable original) {
		if (VERIFY == null) {
			original.run();
			return;
		}

		Map<UUID, Object> before = new HashMap<>(known);
		original.run();
		VERIFY.countComparison();
		Set<UUID> seen = new HashSet<>();
		changed.forEach(marker -> seen.add(marker.getUUID()));

		before.forEach((id, data) -> {
			if (!Objects.equals(data, known.get(id)) && !seen.contains(id) && !gone.contains(id)) VERIFY.report(() -> "marker " + id + " changed unnoticed");
			if (gone.contains(id) && !seen.contains(id) && known.containsKey(id)) VERIFY.report(() -> "marker " + id + " is still there");
		});
		known.keySet().forEach(id -> {
			if (!before.containsKey(id) && !seen.contains(id)) VERIFY.report(() -> "marker " + id + " appeared unnoticed");
		});

		Set<Marker> found = new HashSet<>(changed);
		if (!Iterables.elementsEqual(Iterables.filter(all, found::contains), changed)) VERIFY.report(() -> "the markers have another order: " + changed);
	}
}
