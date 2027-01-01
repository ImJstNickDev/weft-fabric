/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.playerdistance;

import net.minecraft.server.level.ChunkTracker;

/** Never executed, see docs/architecture.md. */
abstract class Skipped extends ChunkTracker {
	private Skipped() {
		super(0, 0, 0);
	}

	void methods() {
		update(0, 0, true);
		runUpdates(0);
		checkEdge(0, 0, 0, true);
		checkNeighbor(0, 0, 0, true);
		checkNeighborsAfterUpdate(0, 0, true);
		getComputedLevel(0, 0, 0);
		computeLevelFromNeighbor(0, 0, 0);
		getLevelFromSource(0);
		isSource(0);
	}
}
