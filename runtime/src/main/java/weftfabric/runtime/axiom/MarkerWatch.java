/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.axiom;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.Vec3;

/**
 * Axiom copies the data of every marker of a level on every tick to find out what it has to send to the players. Here it
 * only gets to see the markers that appeared, moved or got other data, and the ones that are gone. Position and data are
 * immutable objects, so a look at the references is enough.
 */
public final class MarkerWatch {
	private static final String FEATURE = "axiom-markers";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private List<Marker> present = List.of();
	private List<Entity> changed = List.of();
	private Set<UUID> gone = Set.of();
	private int round;

	/** A marker that remembers what Axiom has seen of it. */
	public interface Watched {
		State weft$state();
	}

	/** What Axiom has seen of one marker. */
	public static final class State {
		private @Nullable MarkerWatch watch;
		private int round;
		private @Nullable Vec3 position;
		private @Nullable CustomData data;

		private boolean update(MarkerWatch watch, Vec3 position, @Nullable CustomData data) {
			boolean unchanged = this.watch == watch && this.position == position && this.data == data;
			this.watch = watch;
			this.round = watch.round;
			this.position = position;
			this.data = data;
			return unchanged;
		}
	}

	/** Takes the place of all entities in Axiom's loop. */
	public Iterable<Entity> changed(Iterable<Entity> all) {
		if (!ON) return all;

		round++;
		List<Marker> before = present;
		present = new ArrayList<>(before.size());
		changed = new ArrayList<>();
		gone = new HashSet<>();

		for (Entity entity : all) {
			if (!(entity instanceof Marker marker)) continue;

			present.add(marker);
			if (!((Watched) marker).weft$state().update(this, marker.position(), marker.get(DataComponents.CUSTOM_DATA))) changed.add(marker);
		}

		for (Marker marker : before) {
			State state = ((Watched) marker).weft$state();
			if (state.watch != this || state.round != round) gone.add(marker.getUUID());
		}

		return VERIFY == null ? changed : all;
	}

	/** Takes the place of all markers Axiom knows when it looks for the ones that are gone. */
	public Set<UUID> gone(Set<UUID> known) {
		return !ON || VERIFY != null ? known : gone;
	}

	/** @param known what Axiom remembers about the markers */
	public void update(Map<UUID, ?> known, Runnable original) {
		if (VERIFY == null) {
			original.run();
			return;
		}

		Map<UUID, Object> before = new HashMap<>(known);
		original.run();
		Set<UUID> expected = new HashSet<>(gone);
		changed.forEach(marker -> expected.add(marker.getUUID()));
		VERIFY.countComparison();
		before.forEach((id, data) -> {
			if (!Objects.equals(data, known.get(id)) && !expected.contains(id)) VERIFY.report(() -> "marker " + id + " changed unnoticed");
		});
		known.keySet().forEach(id -> {
			if (!before.containsKey(id) && !expected.contains(id)) VERIFY.report(() -> "marker " + id + " appeared unnoticed");
		});
	}
}
