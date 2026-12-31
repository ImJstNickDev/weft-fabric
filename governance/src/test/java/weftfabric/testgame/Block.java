/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testgame;

/** A class of the test game. Mods and we change it. */
public class Block implements Runnable {
	@Override
	public void run() {
		Log.LINES.add("run");
		hidden();
	}

	private void hidden() {
		Log.LINES.add("hidden");
	}
}
