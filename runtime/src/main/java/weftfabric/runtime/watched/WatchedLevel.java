/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import net.minecraft.server.level.ServerPlayer;

/** A level, as far as it knows what its players see: ChunkMap. */
public interface WatchedLevel {
	WatchedEntities weft$watchedEntities();

	/** In chunks. */
	int weft$viewDistance(ServerPlayer player);
}
