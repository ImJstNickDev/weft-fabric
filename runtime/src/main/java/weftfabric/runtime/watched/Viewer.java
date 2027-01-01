/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

/** A player who looks around. */
interface Viewer {
	/** What stands for the player in {@link Watched#weft$seenBy()}. */
	Object key();

	int chunkX();

	int chunkZ();

	/** In chunks. Nothing farther away can be seen. */
	int distance();

	boolean hasChunk(int x, int z);

	boolean sees(Watched watched);

	/** Whether the player should see something in a chunk that it has. */
	boolean shouldSee(Watched watched);
}
