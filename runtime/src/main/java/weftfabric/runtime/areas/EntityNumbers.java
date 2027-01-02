/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Numbers for the entities that an area makes. Much depends on the number of an entity, for example in which tick a mob
 * thinks, so it must not depend on which thread was faster. Each area takes its numbers from a block of its own.
 *
 * <p>A block is used to its end, also over many ticks, and only then comes the next one. So at most two blocks for each area
 * are left over when the server stops.
 */
final class EntityNumbers {
	static final int BLOCK = 1024;

	/** As in vanilla this is the number that was given away last. */
	private final AtomicInteger last = new AtomicInteger();
	/** The last number of the block. */
	private int end;
	/** The next block starts behind this number. */
	private int spare;
	private boolean hasSpare;

	/** Only at rest, and for one area after the other: what it gets depends on nothing but the game. */
	void prepare(AtomicInteger ofServer) {
		if (hasSpare) return;

		spare = ofServer.getAndAdd(BLOCK);
		hasSpare = true;
	}

	/** Whoever gets this calls {@code incrementAndGet} on it once. */
	AtomicInteger next(AtomicInteger ofServer) {
		if (last.get() == end) startBlock(ofServer);
		return last;
	}

	private void startBlock(AtomicInteger ofServer) {
		// Without a spare one the area has made more than a thousand entities since the last rest. No number is given away twice
		// then either, but if two areas do that at once, their blocks depend on which one was faster.
		if (!hasSpare) spare = ofServer.getAndAdd(BLOCK);

		hasSpare = false;
		last.set(spare);
		end = spare + BLOCK;
	}
}
