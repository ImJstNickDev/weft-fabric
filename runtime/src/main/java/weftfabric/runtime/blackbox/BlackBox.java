/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import weftfabric.launch.Features;

import net.fabricmc.loader.api.FabricLoader;

/** Knows what the server thread does at the moment. The mixins call it on the server thread only. */
public final class BlackBox {
	public static final boolean ON = Features.isOn("blackbox");

	private static volatile Pass pass = Pass.NONE;
	private static boolean watching;

	private BlackBox() { }

	public static Pass pass() {
		return pass;
	}

	public static void startPass(int tick) {
		pass = new Pass(tick);

		if (!watching) {
			watching = true;
			Pass.NONE.enters(null, null); // so that nothing it noted while the server started stays in memory
			long limitSeconds = Math.max(1, Integer.getInteger("weftfabric.blackbox.seconds", 5));
			Watcher watcher = new Watcher(limitSeconds, FabricLoader.getInstance().getGameDir().resolve("weft-fabric"));
			Thread.ofPlatform().daemon().name("weft-fabric black box").start(watcher);
		}
	}

	public static void stop() {
		pass = Pass.NONE;
	}
}
