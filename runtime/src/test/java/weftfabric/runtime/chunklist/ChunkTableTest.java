/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import org.junit.jupiter.api.Test;

class ChunkTableTest {
	/** Does the same as the game, which keeps its places in another kind of map and collects the chunks in every tick. */
	@Test
	void hasTheListOfTheGameInItsOrder() {
		Random random = new Random(5);
		ChunkTable<String> table = new ChunkTable<>();
		Long2ByteOpenHashMap places = new Long2ByteOpenHashMap();
		Map<Long, String> ready = new HashMap<>();
		Set<String> counted = new HashSet<>();
		int made = 0;

		for (int tick = 0; tick < 3000; tick++) {
			boolean isGrowing = tick / 500 % 2 == 0; // the maps become larger and smaller again

			for (int i = random.nextInt(12); i > 0; i--) {
				long pos = random.nextInt(60) - 30L | (long) random.nextInt(60) << 32;

				switch (random.nextInt(4)) {
				case 0 -> {
					if (ready.remove(pos) == null) ready.put(pos, "chunk " + made++);
					table.forget(pos);
				}
				case 1 -> {
					if (places.containsKey(pos)) {
						int change = places.get(pos) == 0 || random.nextBoolean() ? 1 : -1;
						places.addTo(pos, (byte) change);
						table.add(pos, change);
					}
				}
				default -> {
					if (isGrowing) {
						byte reasons = (byte) random.nextInt(3);
						places.put(pos, reasons);
						table.set(pos, reasons);
					} else if (!places.isEmpty()) {
						pos = places.keySet().iterator().nextLong();
						places.remove(pos);
						table.remove(pos);
					}
				}
				}
			}

			if (random.nextInt(4) == 0) ready.putIfAbsent(random.nextInt(60) - 30L, "chunk " + made++); // nobody tells the table

			List<String> expected = new ArrayList<>();

			for (LongIterator keys = places.keySet().iterator(); keys.hasNext();) {
				long pos = keys.nextLong();
				if (places.get(pos) > 0 && ready.containsKey(pos)) expected.add(ready.get(pos));
			}

			List<String> ours = table.update(ready::get, chunk -> assertTrue(counted.add(chunk)), chunk -> assertTrue(counted.remove(chunk)));
			assertEquals(expected, ours);
			assertEquals(new HashSet<>(expected), counted);
		}
	}

	/** Places that are not in the list can change the order of the others. */
	@Test
	void keepsTheOrderWhenOthersComeAndGo() {
		Random random = new Random(7);
		ChunkTable<String> table = new ChunkTable<>();
		Long2ByteOpenHashMap places = new Long2ByteOpenHashMap();

		for (int tick = 0; tick < 3000; tick++) {
			long pos = random.nextInt(40) | (long) random.nextInt(4) << 32;

			if (places.containsKey(pos)) {
				places.remove(pos);
				table.remove(pos);
			} else {
				byte reasons = (byte) random.nextInt(2);
				places.put(pos, reasons);
				table.set(pos, reasons);
			}

			List<String> expected = new ArrayList<>();

			for (LongIterator keys = places.keySet().iterator(); keys.hasNext();) {
				long key = keys.nextLong();
				if (places.get(key) > 0) expected.add("chunk " + key);
			}

			assertEquals(expected, table.update(key -> "chunk " + key, chunk -> { }, chunk -> { }));
		}
	}

	@Test
	void knowsWhatIsNotReadyAnyMore() {
		ChunkTable<String> table = new ChunkTable<>();
		table.set(7, 1);
		table.update(pos -> "chunk", chunk -> { }, chunk -> { });
		assertTrue(table.isReady(7, "chunk") && !table.isStale());

		table.forget(7);
		assertTrue(!table.isReady(7, "chunk") && table.isStale());
	}
}
