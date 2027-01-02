/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;

class LandTest {
	private final Land land = new Land();
	private final Long2ObjectMap<Cell> loaded = new Long2ObjectLinkedOpenHashMap<>();

	/** {@link ChunkPos} can only be used after this. */
	@BeforeAll
	static void prepareGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private void join(int x, int z) {
		loaded.put(ChunkPos.asLong(x, z), land.join(x, z, null));
	}

	private void leave(int x, int z) {
		land.leave(x, z, loaded.remove(ChunkPos.asLong(x, z)));
	}

	private Area areaAt(int x, int z) {
		land.refresh();
		return land.cellAt(x, z).area;
	}

	@Test
	void cellsThatTouchAreOneArea() {
		join(0, 0);
		join(4, 4); // the cells touch at a corner
		join(12, 0);
		assertSame(areaAt(0, 0), areaAt(4, 4));
		assertNotSame(areaAt(0, 0), areaAt(12, 0));
		assertTrue(land.isDivided());

		join(8, 3);
		assertSame(areaAt(0, 0), areaAt(12, 0));
		assertFalse(land.isDivided());
	}

	@Test
	void areaFallsApartWhenTheChunkBetweenLeaves() {
		for (int x = 0; x < 12; x += 4) join(x, 0);
		assertEquals(1, areas());
		leave(4, 0);
		assertEquals(2, areas());
		assertNull(land.cellAt(4, 0));
	}

	@Test
	void searchesOnlyWhenACellComesOrGoes() {
		join(0, 0);
		assertTrue(land.hasChanged());
		land.refresh();

		join(3, 3);
		leave(0, 0);
		assertFalse(land.hasChanged());
		leave(3, 3);
		assertTrue(land.hasChanged());
		assertEquals(0, areas());
	}

	@Test
	void ordersAreasByTheirSmallestCell() {
		int[] places = {40, -40, 0, 16, -16};
		for (int x : places) join(x, x);
		land.refresh();
		assertEquals(List.of(0, 1, 2, 3, 4), land.areas().stream().map(area -> area.number).toList());
		assertEquals(land.areas().stream().map(Area::place).sorted().toList(), land.areas().stream().map(Area::place).toList());
	}

	@Test
	void newCellBelongsToNobodyBeforeTheSearch() {
		join(0, 0);
		Area area = areaAt(0, 0);
		join(4, 0);
		assertFalse(land.isOn(4, 0, area));
		assertSame(area, land.cellAt(0, 0).area);
		assertTrue(land.isOn(4, 0, areaAt(4, 0)));
	}

	@Test
	void landThatTouchesAnotherAreaBelongsToNobody() {
		join(0, 0);
		join(40, 0);
		Area first = areaAt(0, 0);
		land.loadFor(first);

		join(4, 0);
		join(20, 0); // touches nobody
		assertTrue(land.isOn(4, 0, first) && land.isOn(20, 0, first));
		assertFalse(land.isJoined());

		join(36, 4); // the cells touch at a corner
		assertNull(land.cellAt(36, 4).area);
		assertTrue(land.isJoined());
		join(32, 4); // touches only what came last
		assertNull(land.cellAt(32, 4).area);

		land.loadFor(null);
		assertSame(areaAt(40, 0), areaAt(32, 4));
		assertFalse(land.isJoined());
	}

	@Test
	void looksInTheLastCellFirst() {
		join(0, 0);
		Cell last = land.cellAt(0, 0);
		assertSame(last, land.cellAt(3, 3, last));
		assertNull(land.cellAt(4, 0, last));
		assertNull(new Land().cellAt(0, 0, last)); // the same place in another level

		leave(0, 0);
		assertNull(land.cellAt(0, 0, last));
		join(0, 0);
		assertNotSame(last, land.cellAt(0, 0, last));
		assertSame(land.cellAt(0, 0), land.cellAt(0, 0, last));
	}

	/** Chunks come and go at random places, and after each step everything has to be as in a completely new search. */
	@Test
	void alwaysAgreesWithANewSearch() {
		Random random = new Random(7);

		for (int step = 0; step < 4000; step++) {
			int x = random.nextInt(60) - 30, z = random.nextInt(60) - 30;

			if (loaded.containsKey(ChunkPos.asLong(x, z))) {
				leave(x, z);
			} else if (loaded.size() < 150) {
				join(x, z);
			}

			land.refresh();
			assertNull(LandSearch.difference(loaded.keySet(), land));
		}
	}

	@Test
	void newSearchFindsMistakes() {
		join(0, 0);
		join(20, 0);
		land.refresh();
		land.cellAt(20, 0).area = land.cellAt(0, 0).area;
		assertNotNull(LandSearch.difference(loaded.keySet(), land));

		loaded.put(ChunkPos.asLong(40, 0), null);
		assertNotNull(LandSearch.difference(loaded.keySet(), land));
	}

	private int areas() {
		land.refresh();
		return land.areas().size();
	}
}
