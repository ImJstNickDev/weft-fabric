/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

import net.minecraft.core.SectionPos;

/** What the game keeps for each entity that players can see: ChunkMap.TrackedEntity. */
public interface Tracked {
	LastLook weft$lastLook();

	/** Where the entity was when the tracker last looked. */
	SectionPos weft$lastSection();
}
