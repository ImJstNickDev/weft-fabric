/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class CallsTest {
	/** The counting part of ServerEntity.sendChanges, for an entity that does not move. */
	private static final class Sender implements SentCounters {
		private final int interval;
		private int tickCount;
		private int teleportDelay;

		Sender(int interval) {
			this.interval = interval;
		}

		/** Returns what is sent about the position. */
		String sendChanges(boolean isFlagSet) {
			String sent = "";

			if (tickCount % interval == 0 || isFlagSet) {
				teleportDelay++;

				if (teleportDelay > 400) {
					teleportDelay = 0;
					sent = "full";
				} else if (tickCount % 60 == 0) {
					sent = "again";
				}
			}

			tickCount++;
			return sent;
		}

		@Override
		public void weft$setTickCount(int calls) {
			tickCount = calls;
		}

		@Override
		public int weft$teleportDelay() {
			return teleportDelay;
		}

		@Override
		public void weft$setTeleportDelay(int comparisons) {
			teleportDelay = comparisons;
		}
	}

	/** What is sent without a movement has to come in the same ticks, and hardly any other call may be made. */
	@Test
	void sendsTheSameInTheSameTicks() {
		Random random = new Random(3);

		for (int interval : new int[] {1, 2, 3, 10, 20, Integer.MAX_VALUE}) {
			Sender game = new Sender(interval);
			Sender ours = new Sender(interval);
			Calls calls = new Calls(interval);
			int made = 0;

			for (int tick = 0; tick < 50_000; tick++) {
				boolean isFlagSet = random.nextInt(500) == 0;
				String expected = game.sendChanges(isFlagSet);
				String sent = "";

				if (isFlagSet || calls.isComparison() && calls.isFull()) {
					calls.make(ours);
					sent = ours.sendChanges(isFlagSet);
					assertEquals(game.tickCount, ours.tickCount);
					assertEquals(game.teleportDelay, ours.teleportDelay);
					made++;
				} else {
					calls.leaveOut();
				}

				assertEquals(expected, sent, "interval " + interval + ", tick " + tick);
			}

			assertTrue(made < 50_000 / 40, made + " calls with the interval " + interval);
		}
	}
}
