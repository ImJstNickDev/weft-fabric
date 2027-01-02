/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.locatorbar;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

import net.minecraft.world.phys.Vec3;

/** Knows where everybody of a level was in the last tick. */
public final class Moves {
	/** A player who stands still also gets what has changed without a step, such as the game mode. The client sends a step in every 20th tick. */
	private static final int ALL_EVERY = 20;

	private Map<Object, Vec3> places = new IdentityHashMap<>();
	private int ticks;

	/** Then everybody is new. */
	void forget() {
		if (!places.isEmpty()) places = new IdentityHashMap<>();
	}

	/** Calls {@code update} for everybody who sees somebody on the bar, if one of the two has moved. */
	<P, S> void tick(Set<P> players, Set<S> shown, Function<Object, Vec3> place, BiConsumer<P, S> update) {
		Map<Object, Vec3> now = new IdentityHashMap<>();
		for (P player : players) now.put(player, place.apply(player));
		for (S other : shown) now.put(other, place.apply(other));
		Map<Object, Vec3> before = ticks++ % ALL_EVERY == 0 ? Map.of() : places;
		places = now;

		for (P player : players) {
			boolean hasMoved = before.get(player) != now.get(player); // a new object after every change

			for (S other : shown) {
				if (other != player && (hasMoved || before.get(other) != now.get(other))) update.accept(player, other);
			}
		}
	}
}
