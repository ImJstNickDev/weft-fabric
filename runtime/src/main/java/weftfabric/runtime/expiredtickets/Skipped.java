/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.expiredtickets;

import net.minecraft.server.level.ChunkTracker;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ChunkTracker levels) {
		levels.update(0, 0, false);
	}
}
