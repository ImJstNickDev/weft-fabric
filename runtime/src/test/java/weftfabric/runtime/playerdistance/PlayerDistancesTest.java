/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.playerdistance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;

class PlayerDistancesTest {
	private final PlayerDistances distances = new PlayerDistances();
	private final Long2IntOpenHashMap known = new Long2IntOpenHashMap();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	PlayerDistancesTest() {
		known.defaultReturnValue(PlayerDistances.FAR);
	}

	/** Returns how many chunks have another distance now. */
	private int update() {
		int[] ret = {0};

		distances.update(known::get, (chunk, distance) -> {
			ret[0]++;

			if (distance == PlayerDistances.FAR) {
				known.remove(chunk);
			} else {
				known.put(chunk, distance);
			}
		});
		assertFalse(distances.hasChanges());
		return ret[0];
	}

	private void expect(List<Long> players, int reach) {
		Long2IntOpenHashMap expected = new Long2IntOpenHashMap();

		for (long player : players) {
			for (int x = -reach; x <= reach; x++) {
				for (int z = -reach; z <= reach; z++) {
					expected.mergeInt(ChunkPos.asLong(ChunkPos.getX(player) + x, ChunkPos.getZ(player) + z), Math.max(Math.abs(x), Math.abs(z)), Math::min);
				}
			}
		}

		assertEquals(expected, known);
	}

	@Test
	void tellsOnlyWhatHasChanged() {
		distances.setViewDistance(6);
		distances.addPlayer(ChunkPos.asLong(0, 0));
		assertEquals(13 * 13, update());
		assertEquals(0, update());

		distances.removePlayer(ChunkPos.asLong(0, 0));
		distances.addPlayer(ChunkPos.asLong(1, 0));
		update();
		expect(List.of(ChunkPos.asLong(1, 0)), 6);

		distances.removePlayer(ChunkPos.asLong(1, 0));
		update();
		assertEquals(0, known.size());
	}

	@Test
	void remembersWhatTheLastUpdateHasChangedAndNothingElse() {
		long near = ChunkPos.asLong(1, 0), corner = ChunkPos.asLong(-6, 0), other = ChunkPos.asLong(99, 0);
		distances.setViewDistance(6);
		distances.addPlayer(ChunkPos.asLong(0, 0));
		update();
		assertEquals(List.of(PlayerDistances.FAR, PlayerDistances.FAR, 7), List.of(distances.before(near, 7), distances.before(corner, 7), distances.before(other, 7)));

		distances.removePlayer(ChunkPos.asLong(0, 0));
		distances.addPlayer(ChunkPos.asLong(1, 0));
		update();
		assertEquals(List.of(1, 6, 7), List.of(distances.before(near, 7), distances.before(corner, 7), distances.before(other, 7)));

		update();
		assertEquals(List.of(7, 7, 7), List.of(distances.before(near, 7), distances.before(corner, 7), distances.before(other, 7)));
	}

	@Test
	void looksFartherWithALargerViewDistance() {
		distances.setViewDistance(3);
		distances.addPlayer(ChunkPos.asLong(5, -5));
		update();
		distances.setViewDistance(5);
		update();
		expect(List.of(ChunkPos.asLong(5, -5)), 5);

		distances.setViewDistance(2);
		assertEquals(0, update());
	}

	@Test
	void knowsTheNearestOfManyPlayers() {
		Random random = new Random(3);
		List<Long> players = new ArrayList<>();
		distances.setViewDistance(4);

		for (int round = 0; round < 3000; round++) {
			for (int i = random.nextInt(3); i >= 0; i--) {
				long chunk = ChunkPos.asLong(random.nextInt(20) - 10, random.nextInt(20) - 10);

				if (players.size() > 8 || players.contains(chunk)) {
					distances.removePlayer(players.remove(random.nextInt(players.size())));
				} else {
					players.add(chunk);
					distances.addPlayer(chunk);
				}
			}

			update();
			expect(players, 4);
		}
	}
}
