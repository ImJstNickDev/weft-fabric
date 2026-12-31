/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import net.minecraft.server.MinecraftServer;

/** What the feature "bypassing" leaves out. */
final class Skipped {
	private Skipped() { }

	static void methods(MinecraftServer server) {
		server.getMotd();
	}
}
