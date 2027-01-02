/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

/** A chunk whose inhabited time can run without a visit in every tick. */
public interface Inhabited {
	void weft$start(InhabitedClock clock);

	/** Adds up what came together and ends the count. */
	void weft$stop();

	boolean weft$isCounted();
}
