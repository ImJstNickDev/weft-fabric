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
		clock.next();
		assertEquals(3, clock.since(start, "second"));
		assertEquals(0, clock.since(start, "first"));
		clock.next();
		assertEquals(3, clock.since(start, "first"));

		clock.end();
		assertEquals(3, clock.since(start, "second"));
		assertEquals(3, clock.since(start, "first"));
	}
}
