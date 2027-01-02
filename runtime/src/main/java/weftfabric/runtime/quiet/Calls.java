/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

/**
 * Counts the calls of ServerEntity.sendChanges for one entity, with those that were left out. The game sends the position
 * again in every 60th call, and after 400 comparisons in full, whether the entity has moved or not. That stays so.
 */
final class Calls {
	private static final int FULL_EVERY = 60; // ServerEntity.FORCED_POS_UPDATE_PERIOD
	private static final int MAP_EVERY = 10;
	private static final int COMPARISONS = 400; // ServerEntity.FORCED_TELEPORT_PERIOD

	private final int interval;
	private int calls;
	private int comparisonsLeftOut;
	/** How many comparisons there were since the last full position, or more. */
	private int delay;

	Calls(int interval) {
		this.interval = interval;
	}

	/** Whether the next call compares the entity with what was sent, even if no flag is set. */
	boolean isComparison() {
		return calls % interval == 0;
	}

	boolean isFull() {
		return calls % FULL_EVERY == 0 || delay >= COMPARISONS;
	}

	boolean isForMaps() {
		return calls % MAP_EVERY == 0;
	}

	void leaveOut() {
		if (isComparison()) {
			comparisonsLeftOut++;
			delay++;
		}

		calls++;
	}

	/** Called before the game makes a call. Tells it about those that were left out. */
	void make(SentCounters counters) {
		counters.weft$setTickCount(calls++);
		delay = counters.weft$teleportDelay() + comparisonsLeftOut;
		counters.weft$setTeleportDelay(delay);
		delay++;
		comparisonsLeftOut = 0;
	}
}
