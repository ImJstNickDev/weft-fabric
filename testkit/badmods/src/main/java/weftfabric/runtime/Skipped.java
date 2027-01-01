/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import weftfabric.runtime.mixin.DifficultyInvoker;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** What the feature "bypassing" leaves out. */
final class Skipped {
	private Skipped() { }

	static void methods(MinecraftServer server, ServerPlayer player) {
		server.getMotd();
		((DifficultyInvoker) server).callSendDifficultyUpdate(player);
	}
}
