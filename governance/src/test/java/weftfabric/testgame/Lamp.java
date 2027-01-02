/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testgame;

/** Uses a field of another class and has one that a mod uses. */
public final class Lamp {
	public static boolean isLit;

	private Lamp() { }

	public static int runsOf(Block block) {
		return block.runs;
	}
}
