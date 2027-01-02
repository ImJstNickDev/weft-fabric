/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/** Stands where the engine is. */
public final class TakesLock {
	private TakesLock() {
	}

	public static void around(Object lock, Runnable work) {
		synchronized (lock) {
			work.run();
		}
	}
}
