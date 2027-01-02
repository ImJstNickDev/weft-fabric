/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.quiet;

/** What ServerEntity counts. */
public interface SentCounters {
	void weft$setTickCount(int calls);

	int weft$teleportDelay();

	void weft$setTeleportDelay(int comparisons);
}
