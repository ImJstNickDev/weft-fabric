/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import java.util.List;

import weftfabric.testgame.Block;

/** Here the test feature "shared" keeps the number of runs. The others need something to call. */
public final class Runs {
	private static int runs = 10;

	private Runs() { }

	public static int get(Block block) {
		return runs;
	}

	public static void set(Block block, int value) {
		runs = value;
	}

	public static List<String> same(List<String> original) {
		return original;
	}

	public static void beforeSwitch() { }
}
