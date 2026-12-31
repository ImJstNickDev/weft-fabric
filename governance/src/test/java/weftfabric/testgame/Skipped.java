/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testgame;

/** Lists what the test feature "bypassing" leaves out. */
final class Skipped {
	private Skipped() { }

	static void methods(Block block) {
		block.run();
	}
}
