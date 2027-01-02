/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.areas.LevelTicksAccessor;

import net.minecraft.server.level.ServerLevel;

/**
 * Verify mode: compares the land, which is changed chunk by chunk, with the result of a complete new search. The chunks for
 * that come from vanilla's own list, which holds every chunk whose scheduled ticks belong to the level.
 */
final class LandCheck {
	private static final @Nullable Verify VERIFY = Features.isVerified(AreaCount.FEATURE) ? Verify.of(AreaCount.FEATURE) : null;
	static final boolean ON = VERIFY != null;

	private LandCheck() { }

	/** To be called when no search is due. */
	static void compare(ServerLevel level, Land land) {
		VERIFY.countComparison();
		String difference = LandSearch.difference(((LevelTicksAccessor) level.getBlockTicks()).weft$allContainers().keySet(), land);
		if (difference != null) VERIFY.report(() -> "the land of " + level.dimension().location() + ": " + difference);
	}
}
