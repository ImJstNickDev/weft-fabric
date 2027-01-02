/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearplayers;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

class PlayerPlacesTest {
	private final Random random = new Random(1);
	private final List<Somebody> all = new ArrayList<>();
	private final PlayerPlaces<Somebody> places = new PlayerPlaces<>();

	private static final class Somebody {
		Vec3 place;
		boolean fits;
	}

	/** Few different places, so that many are equally near. */
	private Vec3 anywhere() {
		return new Vec3(random.nextInt(5), random.nextInt(3), random.nextInt(5));
	}

	/** The loop of the game. The limit for those around somebody else is not part of it, but of what it asks. */
	private @Nullable Somebody expected(Vec3 to, double reach, Predicate<Somebody> fits) {
		double best = -1.0;
		Somebody ret = null;

		for (Somebody player : all) {
			if (!fits.test(player)) continue;

			double squared = player.place.distanceToSqr(to);

			if ((reach < 0.0 || squared < reach * reach) && (best == -1.0 || squared < best)) {
				best = squared;
				ret = player;
			}
		}

		return ret;
	}

	@Test
	void findsTheSameAsTheGame() {
		for (int i = 0; i < 20_000; i++) {
			if (random.nextInt(10) == 0) {
				if (all.size() > random.nextInt(10)) {
					all.remove(random.nextInt(all.size()));
				} else {
					Somebody player = new Somebody();
					player.place = anywhere();
					player.fits = random.nextInt(3) != 0;
					all.add(player);
				}

				places.update(all, player -> player.place);
			} else if (!all.isEmpty()) {
				Somebody player = all.get(random.nextInt(all.size()));
				player.place = anywhere();
				places.moved(player, player.place);
			}

			Vec3 to = anywhere(), around = anywhere();
			double reach = random.nextInt(6) - 1.0, most = random.nextInt(20);
			assertSame(expected(to, reach, player -> player.fits), places.nearest(to.x, to.y, to.z, reach, player -> player.fits));
			assertSame(expected(to, reach, player -> true), places.nearest(to.x, to.y, to.z, reach, null));
			assertSame(expected(to, -1.0, player -> player.fits && player.place.distanceToSqr(around) <= most),
					places.nearestOfThoseAround(around, most, to.x, to.y, to.z, player -> player.fits));
		}
	}

	@Test
	void asksNobodyWhoIsTooFarAway() {
		Somebody player = new Somebody();
		player.place = new Vec3(100, 0, 0);
		places.update(List.of(player), known -> known.place);
		Predicate<Somebody> never = asked -> {
			throw new AssertionError();
		};

		assertNull(places.nearest(0, 0, 0, 100, never));
		assertNull(places.nearestOfThoseAround(Vec3.ZERO, 99.9 * 99.9, 0, 0, 0, never));
	}
}
