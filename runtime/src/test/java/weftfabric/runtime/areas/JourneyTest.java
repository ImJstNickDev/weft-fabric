/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.world.level.ChunkPos;

class JourneyTest {
	private final Journey journey = new Journey();

	@Test
	void whoWalksIsNeverNew() {
		for (int x = 0; x < 100; x++) assertFalse(journey.isRecent(new ChunkPos(x, -x), x));
	}

	@Test
	void whoWasBroughtHereIsNewForThreeMinutes() {
		assertFalse(journey.isRecent(new ChunkPos(0, 0), 50), "nobody knows where it was before");
		assertFalse(journey.isRecent(new ChunkPos(2, 2), 51), "an enderman can do that");
		assertTrue(journey.isRecent(new ChunkPos(2, 5), 100));
		assertTrue(journey.isRecent(new ChunkPos(2, 6), 3699));
		assertFalse(journey.isRecent(new ChunkPos(2, 6), 3700));
	}
}
