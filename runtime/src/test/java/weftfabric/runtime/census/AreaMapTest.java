/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AreaMapTest {
	private static final int VIEW_DISTANCE = 6;
	private static final int SIMULATION_DISTANCE = 4;

	private final AreaMap map = new AreaMap();

	@Test
	void cellsThatTouchAtACornerAreOneArea() {
		map.add(0, 0, 0, 0);
		map.add(0, 4, 4, 0);
		map.add(0, 12, 4, 0);
		map.connect();

		assertEquals(2, map.count());
		assertEquals(map.areaOf(AreaMap.cellOf(0, 3, 3)), map.areaOf(AreaMap.cellOf(0, 7, 7)));
		assertNotEquals(map.areaOf(AreaMap.cellOf(0, 0, 0)), map.areaOf(AreaMap.cellOf(0, 12, 4)));
		assertTrue(map.areaOf(AreaMap.cellOf(0, 8, 4)) < 0);
	}

	@Test
	void coordinatesMayBeNegative() {
		map.add(0, -1, -1, 0);
		map.add(0, 0, 0, 0);
		map.add(0, -1_800_000, 1_800_000, 0);
		map.connect();

		assertEquals(2, map.count());
		assertEquals(map.areaOf(AreaMap.cellOf(0, -4, -4)), map.areaOf(AreaMap.cellOf(0, 3, 3)));
	}

	@Test
	void dimensionsNeverTouch() {
		map.add(0, 0, 0, 1);
		map.add(1, 0, 0, 1);
		map.add(1, 100, 0, 1);
		map.connect();

		assertEquals(3, map.count());
		int[] perLevel = new int[2];
		for (int area = 0; area < map.count(); area++) perLevel[map.levelOf(area)]++;
		assertEquals(1, perLevel[0]);
		assertEquals(2, perLevel[1]);
	}

	/** Loaded land is 17 chunks wide around a player, and a whole cell must be free between two areas. */
	@Test
	void playersAreApartFrom21To24ChunksOn() {
		boolean alwaysTogetherAt20 = true;
		boolean sometimesApartAt21 = false;
		boolean alwaysApartAt24 = true;

		for (int x = 0; x < 4; x++) {
			alwaysTogetherAt20 &= areasOfTwoPlayers(x, 20) == 1;
			sometimesApartAt21 |= areasOfTwoPlayers(x, 21) == 2;
			alwaysApartAt24 &= areasOfTwoPlayers(x, 24) == 2;
		}

		assertTrue(alwaysTogetherAt20);
		assertTrue(sometimesApartAt21);
		assertTrue(alwaysApartAt24);
	}

	private static int areasOfTwoPlayers(int x, int chunksApart) {
		AreaMap map = new AreaMap();
		addPlayer(map, x);
		addPlayer(map, x + chunksApart);
		map.connect();
		return map.count();
	}

	private static void addPlayer(AreaMap map, int playerX) {
		int ticking = SIMULATION_DISTANCE + 1;

		for (int x = -ticking; x <= ticking; x++) {
			for (int z = -ticking; z <= ticking; z++) {
				map.add(0, playerX + x, z, VIEW_DISTANCE + 1 - SIMULATION_DISTANCE);
			}
		}
	}
}
