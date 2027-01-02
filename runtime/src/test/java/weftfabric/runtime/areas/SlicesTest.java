/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class SlicesTest {
	@Test
	void everythingIsDoneOnce() {
		Random random = new Random(7);
		Set<Thread> helpers = ConcurrentHashMap.newKeySet();

		for (int round = 0; round < 2000; round++) {
			int[] visits = new int[random.nextInt(300)], sums = new int[1 + random.nextInt(6)];

			Slices.run(visits.length, sums.length, (slice, from, to) -> {
				helpers.add(Thread.currentThread());
				for (int i = from; i < to; i++) sums[slice] += ++visits[i];
			});

			int sum = 0;
			for (int part : sums) sum += part;
			assertEquals(visits.length, sum);
			for (int visit : visits) assertEquals(1, visit);
		}

		assertTrue(helpers.size() > 2 && helpers.contains(Thread.currentThread()), () -> "only " + helpers);
	}

	@Test
	void anErrorComesBackToTheServerThread() {
		for (int round = 0; round < 200; round++) {
			assertThrows(IllegalStateException.class, () -> Slices.run(100, 4, (slice, from, to) -> {
				if (slice == 2) throw new IllegalStateException("one piece fails");
			}));
		}

		everythingIsDoneOnce();
	}
}
