/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import java.util.List;

/**
 * The inhabited time of a level: all ticks that the chunks in the list have got so far. A chunk only remembers when it came
 * into the list.
 *
 * <p>The game counts for one chunk after the other, and mobs appear in between, perhaps in a chunk whose turn has not come
 * yet. For such a chunk this tick does not count yet.
 */
public final class InhabitedClock {
	private long total;
	private long step;
	/** The list of this tick, null while nobody goes through it. */
	private List<?> turns;
	private int done;
	/** Areas go through parts of the list side by side, so each chunk has to know itself whether it had its turn. */
	private boolean isShared;
	private int tick;

	void begin(List<?> turns, long step) {
		this.turns = turns;
		this.step = step;
		done = 0;
		tick++;
	}

	void share() {
		turns = null;
		isShared = true;
	}

	/** The next chunk of the list has its turn. */
	public void next(Object chunk) {
		if (isShared) {
			((Inhabited) chunk).weft$setLastTurn(tick);
		} else {
			done++;
		}
	}

	void end() {
		total += step;
		turns = null;
		isShared = false;
	}

	public boolean isRunning() {
		return turns != null || isShared;
	}

	boolean isShared() {
		return isShared;
	}

	public long total() {
		return total;
	}

	/** What a chunk of the list has got since a certain time. */
	public long since(long start, Object chunk) {
		return total - start + (isRunning() && hadTurn(chunk) ? step : 0);
	}

	/** Seldom asked: only when a mob or a lightning appears. */
	private boolean hadTurn(Object chunk) {
		if (isShared) return ((Inhabited) chunk).weft$lastTurn() == tick;

		for (int i = Math.min(done, turns.size()) - 1; i >= 0; i--) {
			if (turns.get(i) == chunk) return true;
		}

		return false;
	}
}
