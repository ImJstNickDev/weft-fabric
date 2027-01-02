/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

/** What a sculk block waits for. Its turn does nothing at all until that arrives, and whoever brings it has to call {@link Marked#weft$lookAgain}. */
public interface Quiet {
	boolean weft$hasNothingToDo();

	void weft$setEntry(Marked entry);
}
