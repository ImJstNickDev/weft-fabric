/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

/** Implemented by every entity and every complete chunk. It knows where its turn starts, and with that whose turn it is. */
public interface TurnTaker {
	/** The cell around it, null if it is not on the land. An entity only looks for it before each turn. */
	@Nullable Cell weft$cell();

	void weft$setCell(@Nullable Cell cell);
}
