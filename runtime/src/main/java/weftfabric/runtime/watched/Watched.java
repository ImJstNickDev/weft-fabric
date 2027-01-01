/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.Set;

import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;

/** What the game keeps for each entity that players can see: ChunkMap.TrackedEntity. */
public interface Watched {
	Entity weft$entity();

	/** The players who see the entity. */
	Set<ServerPlayerConnection> weft$seenBy();

	/** How far away it can be seen, in blocks. */
	int weft$range();

	/** The chunk under which WatchedEntities keeps it. Nobody else may change that. */
	long weft$chunk();

	void weft$setChunk(long chunk);
}
