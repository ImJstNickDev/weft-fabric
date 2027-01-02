/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.keptcounts;

/** One mob of a level, and how it is counted at the moment. Only {@link ChunkCounts} changes the fields. */
public abstract class KeptMob {
	final int kind;
	/** Nobody tells us when such a mob starts or stops to count. */
	final boolean isAsked;
	/** In some biome this kind of mob keeps others away. */
	final boolean mayCharge;

	boolean counts;
	/** Only valid if it counts. */
	long chunk;
	/** The place in the list of all mobs, -1 if it is not there. */
	int index = -1;
	boolean isQueued;
	boolean isGone;

	KeptMob(int kind, boolean isAsked, boolean mayCharge) {
		this.kind = kind;
		this.isAsked = isAsked;
		this.mayCharge = mayCharge;
	}

	abstract boolean countsNow();

	abstract long chunkNow();

	final boolean isDifferent() {
		boolean countsNow = countsNow();
		return countsNow != counts || countsNow && chunkNow() != chunk;
	}
}
