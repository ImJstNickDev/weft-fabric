/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;

import net.minecraft.server.level.ServerPlayer;

/** A level, as far as it knows what its players see: ChunkMap. */
public interface WatchedLevel {
	WatchedEntities weft$watchedEntities();

	/** What the game keeps for each entity, by its number. */
	Int2ObjectMap<?> weft$tracked();

	/** In chunks. */
	int weft$viewDistance(ServerPlayer player);
}
