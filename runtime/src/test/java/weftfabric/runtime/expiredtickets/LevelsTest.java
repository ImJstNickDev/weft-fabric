/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.expiredtickets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.junit.jupiter.api.Test;

import net.minecraft.server.level.ChunkTracker;
import net.minecraft.world.level.ChunkPos;

/** What the game makes of a ticket that leaves while another one keeps the level: nothing. */
class LevelsTest {
	private static final int NONE = 45;

	private static final class Levels extends ChunkTracker {
		private final Map<Long, List<Integer>> tickets;
		private final Map<Long, Integer> levels = new HashMap<>();
		private final List<String> changes = new ArrayList<>();

		private Levels(Map<Long, List<Integer>> tickets) {
			super(NONE + 1, 16, 256);
			this.tickets = tickets;
		}

		@Override
		protected int getLevelFromSource(long chunk) {
			return best(tickets, chunk);
		}

		@Override
		protected int getLevel(long chunk) {
			return levels.getOrDefault(chunk, NONE);
		}

		@Override
		protected void setLevel(long chunk, int level) {
			changes.add(new ChunkPos(chunk) + " " + level);
			levels.put(chunk, level);
		}

		private void run() {
			runUpdates(Integer.MAX_VALUE);
		}
	}

	private static int best(Map<Long, List<Integer>> tickets, long chunk) {
		List<Integer> here = tickets.getOrDefault(chunk, List.of());
		return here.isEmpty() ? NONE : Collections.min(here);
	}

	@Test
	void onlyAnotherLevelMatters() {
		int left = 0;

		for (int seed = 0; seed < 300; seed++) {
			Random luck = new Random(seed);
			Map<Long, List<Integer>> tickets = new HashMap<>();
			Levels all = new Levels(tickets), ours = new Levels(tickets);

			for (int step = 0; step < 400; step++) {
				long chunk = ChunkPos.asLong(luck.nextInt(7) - 3, luck.nextInt(7) - 3);
				List<Integer> here = tickets.computeIfAbsent(chunk, k -> new ArrayList<>());

				if (luck.nextInt(8) == 0) {
					all.run();
					ours.run();
					assertEquals(all.changes, ours.changes);
				} else if (here.isEmpty() || luck.nextBoolean()) {
					int level = 31 + luck.nextInt(4), before = best(tickets, chunk);
					here.add(level);
					if (level >= before) continue;
					all.update(chunk, level, true);
					ours.update(chunk, level, true);
				} else {
					int leaving = here.remove(luck.nextInt(here.size())), stays = best(tickets, chunk);
					all.update(chunk, stays, false);

					if (leaving < stays) {
						ours.update(chunk, stays, false);
					} else {
						left++;
					}
				}
			}

			all.run();
			ours.run();
			assertEquals(all.changes, ours.changes);
			assertEquals(all.levels, ours.levels);
		}

		assertTrue(left > 10_000, "only " + left);
	}
}
