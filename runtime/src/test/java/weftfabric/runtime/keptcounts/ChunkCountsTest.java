/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.keptcounts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.areas.SideBySide;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class ChunkCountsTest {
	private static final int KINDS = 3;

	private final ChunkCounts counts = new ChunkCounts(KINDS);
	private final List<Animal> animals = new ArrayList<>();
	private final Set<Long> complete = new HashSet<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static final class Animal extends KeptMob {
		private boolean isNamed;
		private long place;

		Animal(int kind, boolean isAsked, long place) {
			super(kind, isAsked, false);
			this.place = place;
		}

		@Override
		boolean countsNow() {
			return !isNamed;
		}

		@Override
		long chunkNow() {
			return place;
		}
	}

	private Animal add(int kind, boolean isAsked, long place) {
		Animal ret = new Animal(kind, isAsked, place);
		animals.add(ret);
		counts.changed(ret);
		return ret;
	}

	private void remove(Animal animal) {
		animals.remove(animal);
		animal.isGone = true;
		counts.changed(animal);
	}

	private void update() {
		counts.update(complete::contains, mob -> fail("nothing was missed"));
	}

	/** Counts all animals, as the game does. */
	private void check() {
		int[] totals = new int[KINDS];
		Map<Long, int[]> expected = new HashMap<>();

		for (Animal animal : animals) {
			if (animal.isNamed || !complete.contains(animal.place)) continue;

			totals[animal.kind]++;
			expected.computeIfAbsent(animal.place, place -> new int[KINDS])[animal.kind]++;
		}

		Map<Long, int[]> found = new HashMap<>();

		for (ChunkCounts.Cell cell : counts.cells()) {
			if (cell.isComplete()) found.put(cell.pos.toLong(), cell.mobs);
		}

		assertEquals(expected.keySet(), found.keySet());
		expected.forEach((place, numbers) -> assertEquals(List.of(numbers[0], numbers[1], numbers[2]), List.of(found.get(place)[0], found.get(place)[1], found.get(place)[2])));
		for (int kind = 0; kind < KINDS; kind++) assertEquals(totals[kind], counts.total(kind));
	}

	@Test
	void staysEqualToAFullCount() {
		Random random = new Random(7);
		for (long place = 0; place < 15; place++) complete.add(place);

		for (int tick = 0; tick < 3000; tick++) {
			for (int i = random.nextInt(6); i > 0; i--) {
				Animal animal = animals.isEmpty() ? null : animals.get(random.nextInt(animals.size()));

				switch (random.nextInt(5)) {
				case 0, 1 -> add(random.nextInt(KINDS), random.nextInt(4) == 0, random.nextInt(20));
				case 2 -> {
					if (animal != null) remove(animal);
				}
				case 3 -> {
					if (animal == null) break;
					animal.place = random.nextInt(20);
					counts.changed(animal);
				}
				default -> {
					if (animal == null) break;
					animal.isNamed = !animal.isNamed;
					if (!animal.isAsked) counts.changed(animal);
				}
				}
			}

			if (tick % 100 == 0) complete.add(15L + random.nextInt(5));
			update();
			check();
		}
	}

	@Test
	void chunkThatIsLoadedAgainIsNotCompleteYet() {
		complete.add(1L);
		complete.add(2L);
		Animal first = add(0, false, 1);
		Animal walking = add(0, false, 2);
		update();

		// All this happens between two counts, and the one that walks is the first in the list.
		counts.changed(walking);
		remove(first);
		complete.remove(1L);
		walking.place = 1;
		counts.changed(walking);
		update();
		check();

		complete.add(1L);
		update();
		check();
	}

	@Test
	void secondLookRepairsWhatWasMissed() {
		complete.add(1L);
		complete.add(2L);
		for (int i = 0; i < 500; i++) add(1, false, 1 + i % 2);
		update();
		animals.get(77).isNamed = true;
		animals.get(300).place = 2;
		complete.remove(2L);

		Set<KeptMob> missed = new HashSet<>();
		for (int i = 0; i < 2 * ChunkCounts.LOOK_AGAIN; i++) counts.update(complete::contains, missed::add);

		assertTrue(missed.contains(animals.get(77)) && missed.contains(animals.get(300)));
		check();
	}

	@Test
	void levelThatStandsStillForgetsWhatIsGone() {
		for (int i = 0; i < 100_000; i++) remove(add(0, true, i));
		Animal animal = add(0, false, 1);
		complete.add(1L);
		update();
		check();
		assertEquals(0, animal.index);
	}

	/** Every area has places and animals of its own, and the numbers belong to all of them. */
	@Test
	@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void areasOnSeveralThreadsCountTheSame() {
		int areas = 4;

		for (int seed = 0; seed < 10; seed++) {
			SideBySide level = new SideBySide(areas, seed % 5 != 0);
			List<List<Animal>> animalsOfAreas = new ArrayList<>();
			for (int area = 0; area < areas; area++) animalsOfAreas.add(new ArrayList<>(animals.subList(area * animals.size() / areas, (area + 1) * animals.size() / areas)));
			List<Random> luck = new ArrayList<>();
			for (int area = 0; area < areas; area++) luck.add(new Random(seed * 10 + area));
			for (long place = 0; place < 100; place++) complete.add(place);

			for (int tick = 0; tick < 40; tick++) {
				List<List<Runnable>> turns = new ArrayList<>();

				for (int area = 0; area < areas; area++) {
					int from = area * 30;
					Random random = luck.get(area);
					List<Animal> own = animalsOfAreas.get(area);
					turns.add(Collections.nCopies(60, () -> changeOne(own, random, from)));
				}

				level.run(turns);
				animals.clear();
				animalsOfAreas.forEach(animals::addAll);
				update();
				check();
			}
		}
	}

	private void changeOne(List<Animal> own, Random random, int from) {
		Animal animal = own.isEmpty() || random.nextInt(4) == 0 ? null : own.get(random.nextInt(own.size()));

		if (animal == null) {
			animal = new Animal(random.nextInt(KINDS), random.nextInt(4) == 0, from + random.nextInt(25));
			own.add(animal);
		} else if (random.nextInt(4) == 0) {
			own.remove(animal);
			animal.isGone = true;
		} else if (random.nextBoolean()) {
			animal.place = from + random.nextInt(25);
		} else {
			animal.isNamed = !animal.isNamed;
		}

		counts.changed(animal);
	}
}
