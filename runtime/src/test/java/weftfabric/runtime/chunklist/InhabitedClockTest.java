/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class InhabitedClockTest {
	@Test
	void countsATickWhenTheChunkHasHadItsTurn() {
		InhabitedClock clock = new InhabitedClock();
		clock.begin(List.of("first", "second"), 1);
		clock.end();
		long start = clock.total();

		clock.begin(List.of("second", "first"), 3);
		assertEquals(0, clock.since(start, "second"));
		clock.next("second");
		assertEquals(3, clock.since(start, "second"));
		assertEquals(0, clock.since(start, "first"));
		clock.next("first");
		assertEquals(3, clock.since(start, "first"));

		clock.end();
		assertEquals(3, clock.since(start, "second"));
		assertEquals(3, clock.since(start, "first"));
	}

	private static final class Chunk implements Inhabited {
		private int lastTurn;

		@Override
		public void weft$start(InhabitedClock clock) { }

		@Override
		public void weft$stop() { }

		@Override
		public boolean weft$isCounted() {
			return true;
		}

		@Override
		public int weft$lastTurn() {
			return lastTurn;
		}

		@Override
		public void weft$setLastTurn(int tick) {
			lastTurn = tick;
		}
	}

	@Test
	void countsTheSameIfAreasShareTheTurns() {
		InhabitedClock clock = new InhabitedClock();
		Chunk first = new Chunk(), second = new Chunk();

		for (int tick = 0; tick < 3; tick++) {
			long start = clock.total();
			clock.begin(List.of(first, second), 2);
			clock.share();
			assertEquals(0, clock.since(start, first));
			clock.next(second); // in any order
			assertEquals(2, clock.since(start, second));
			assertEquals(0, clock.since(start, first));
			clock.next(first);
			assertEquals(2, clock.since(start, first));
			clock.end();
			assertEquals(2, clock.since(start, first));
			assertEquals(2, clock.since(start, second));
		}
	}
}
