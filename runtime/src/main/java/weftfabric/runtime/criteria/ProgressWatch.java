/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.criteria;

/**
 * Counts changes of the advancement progress that waiting criteria of one player ask about. Belongs to the player's
 * advancements and is only used by the thread that ticks the player.
 */
public final class ProgressWatch {
	private long changes;
	private long restarts;

	/** A criterion of a watched advancement was granted or revoked. */
	public void changed() {
		changes++;
	}

	/** Progress objects were replaced, the new ones are not watched yet. */
	public void restarted() {
		restarts++;
		changes++;
	}

	long changes() {
		return changes;
	}

	long restarts() {
		return restarts;
	}

	/** The advancements of a player. */
	public interface Owner {
		ProgressWatch weft$watch();
	}

	/** Progress in one advancement, or in one of its criteria, that reports changes. */
	public interface Watched {
		void weft$reportTo(ProgressWatch watch);
	}
}
