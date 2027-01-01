/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

/** An entity whose turn with the portal comes at the end of its tick. */
public interface LatePortal {
	void weft$endTick();
}
