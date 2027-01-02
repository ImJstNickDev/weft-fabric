/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crowds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.AABB;

class CrowdTest {
	private static final class Mob implements Crowd.Member {
		private AABB box;
		private @Nullable Crowd<?> crowd;
		private int place;

		private Mob(Random luck) {
			move(luck);
		}

		private void move(Random luck) {
			double x = around(luck, 8), y = around(luck, 2), z = around(luck, 8);
			box = new AABB(x, y, z, x + 0.5, y + 1, z + 0.5);
			if (crowd != null) crowd.moved(place, box);
		}

		/** On both sides of zero, and often exactly beside another one. */
		private static double around(Random luck, int size) {
			return luck.nextInt(3) == 0 ? (luck.nextDouble() - 0.5) * size : luck.nextInt(4 * size) / 4.0 - size / 2.0;
		}

		@Override
		public void weft$join(@Nullable Crowd<?> newCrowd, int newPlace) {
			crowd = newCrowd;
			place = newPlace;
		}

		@Override
		public @Nullable Crowd<?> weft$crowd() {
			return crowd;
		}

		@Override
		public int weft$placeInCrowd() {
			return place;
		}

		@Override
		public AABB weft$box() {
			return box;
		}
	}

	private static List<Mob> visitAll(List<Mob> section, AABB box) {
		return section.stream().filter(mob -> mob.box.intersects(box)).toList();
	}

	@Test
	void findsTheSameInTheSameOrder() {
		int found = 0, tooMany = 0;

		for (int seed = 0; seed < 200; seed++) {
			Random luck = new Random(seed);
			List<Mob> section = new ArrayList<>();
			int usual = Crowd.FEWEST + luck.nextInt(60);
			for (int i = 0; i < usual; i++) section.add(new Mob(luck));
			Crowd<Mob> crowd = Crowd.of(section, section.size());

			for (int step = 0; step < 500; step++) {
				int what = luck.nextInt(10);

				if (what == 0 && section.size() < 2 * usual) {
					Mob mob = new Mob(luck);
					section.add(mob);
					crowd.add(mob);
				} else if (what == 1 && section.size() > 1) {
					Mob mob = section.remove(luck.nextInt(section.size()));
					assertTrue(crowd.remove(mob));
					assertNull(mob.crowd);
				} else if (what < 7) {
					section.get(luck.nextInt(section.size())).move(luck);
				} else {
					AABB box = section.get(luck.nextInt(section.size())).box;
					List<Mob> near = new ArrayList<>();
					crowd.near(box).forEachRemaining(near::add);
					List<Mob> touching = visitAll(near, box);
					assertEquals(visitAll(section, box), touching);
					found += touching.size();
					tooMany += near.size() - touching.size();
				}
			}

			crowd.end();
			for (Mob mob : section) assertNull(mob.crowd);
		}

		assertTrue(found > 20_000, "only " + found);
		assertTrue(tooMany < 2 * found, tooMany + " too many for " + found);
	}

	@Test
	void aFewAreNoCrowd() {
		Random luck = new Random(1);
		List<Mob> section = new ArrayList<>();
		for (int i = 1; i < Crowd.FEWEST; i++) section.add(new Mob(luck));
		assertNull(Crowd.of(section, section.size()));
		section.add(new Mob(luck));
		Crowd<Mob> crowd = Crowd.of(section, section.size());

		for (int left = Crowd.FEWEST; left > 0; left--) {
			assertEquals(left < Crowd.FEWEST / 2, crowd.isSmall());
			crowd.remove(section.get(left - 1));
		}
	}

	/** Whoever has gone to another one without a word stays there. */
	@Test
	void theLastCrowdCounts() {
		Random luck = new Random(1);
		List<Mob> section = new ArrayList<>();
		for (int i = 0; i < Crowd.FEWEST; i++) section.add(new Mob(luck));
		Crowd<Mob> before = Crowd.of(section, section.size());
		Crowd<Mob> after = Crowd.of(section, section.size());
		assertEquals(false, before.remove(section.get(3)));
		before.end();
		for (Mob mob : section) assertSame(after, mob.crowd);
	}
}
