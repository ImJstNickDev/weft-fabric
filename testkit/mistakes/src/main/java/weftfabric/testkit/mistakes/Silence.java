/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

/** While something is put back, nobody hears of it. The server only has one thread that moves items. */
public final class Silence {
	public static boolean on;

	private Silence() { }
}
