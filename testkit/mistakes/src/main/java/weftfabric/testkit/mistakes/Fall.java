/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

/** Whether an error broke off a turn in this tick. Carpet catches some of them, and then nobody else hears of it. */
public final class Fall {
	public static boolean happened;

	private Fall() {
	}
}
