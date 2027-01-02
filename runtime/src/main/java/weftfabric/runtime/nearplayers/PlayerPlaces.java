/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearplayers;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Position;

/**
 * Where the players of a level are, in the order of its list and in flat arrays. A search looks at the distance first and asks
 * only those who are near enough, so most of the time nobody.
 *
 * <p>The list of the level tells when it has changed, and every player tells when he moves. Both only happen while
 * no areas run, because whatever moves a player has its turn alone. A search changes nothing, so areas may do it side by side.
 * Adapted from Weft (weft/entity/PlayerIndex.java, GPL-3.0).
 */
public final class PlayerPlaces<P> {
	private List<P> players = List.of();
	private double[] x = {}, y = {}, z = {};

	/** Takes the list as it is now. */
	public void update(List<P> now, Function<? super P, ? extends Position> place) {
		players = List.copyOf(now);
		int size = players.size();
		x = new double[size];
		y = new double[size];
		z = new double[size];

		for (int i = 0; i < size; i++) {
			write(i, place.apply(players.get(i)));
		}
	}

	private void write(int i, Position place) {
		x[i] = place.x();
		y[i] = place.y();
		z[i] = place.z();
	}

	/** Somebody who is not in the list does not matter. */
	public void moved(P player, Position place) {
		for (int i = 0; i < x.length; i++) {
			if (players.get(i) == player) write(i, place);
		}
	}

	public int size() {
		return x.length;
	}

	/**
	 * The first of the nearest players who fit.
	 *
	 * @param reach only players nearer than this, no limit if negative
	 * @param fits only reads, because it is not asked about everybody
	 */
	public @Nullable P nearest(double toX, double toY, double toZ, double reach, @Nullable Predicate<? super P> fits) {
		double best = -1.0;
		P ret = null;

		for (int i = 0; i < x.length; i++) {
			double squared = squared(i, toX, toY, toZ);

			if ((reach < 0.0 || squared < reach * reach) && (best == -1.0 || squared < best) && (fits == null || fits.test(players.get(i)))) {
				best = squared;
				ret = players.get(i);
			}
		}

		return ret;
	}

	/**
	 * The one who fits and is nearest to a place, out of those around somebody else. Asks about each of them, in order.
	 *
	 * @param around in most cases the same place, but at another height
	 * @param mostSquared the square of the largest distance from {@code around}
	 */
	public @Nullable P nearestOfThoseAround(Position around, double mostSquared, double toX, double toY, double toZ, Predicate<? super P> fits) {
		double best = -1.0;
		P ret = null;

		for (int i = 0; i < x.length; i++) {
			if (squared(i, around.x(), around.y(), around.z()) > mostSquared || !fits.test(players.get(i))) continue;

			double squared = squared(i, toX, toY, toZ);

			if (best == -1.0 || squared < best) {
				best = squared;
				ret = players.get(i);
			}
		}

		return ret;
	}

	/** The same steps as in {@code Entity.distanceToSqr}, so that the last digit is the same. */
	private double squared(int i, double toX, double toY, double toZ) {
		double dx = x[i] - toX, dy = y[i] - toY, dz = z[i] - toZ;
		return dx * dx + dy * dy + dz * dz;
	}
}
