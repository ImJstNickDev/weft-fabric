/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import org.jetbrains.annotations.Nullable;

/** Every entity. Those that players can see know what the game keeps for them, all others have nothing. */
public interface Watchable {
	void weft$setWatched(@Nullable Watched watched);
}
