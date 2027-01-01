/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.tickingchunks;

import net.minecraft.server.level.ChunkHolder;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ChunkHolder holder) {
		holder.getTickingChunk();
		holder.getTickingChunkFuture();
	}
}
