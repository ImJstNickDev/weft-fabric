/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import java.util.List;

import weftfabric.runtime.mixin.watched.TrackedEntityInvoker;

import net.minecraft.server.level.ServerPlayer;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(TrackedEntityInvoker tracked, ServerPlayer player) {
		tracked.weft$updatePlayers(List.of(player));
		tracked.weft$updatePlayer(player);
		tracked.weft$removePlayer(player);
	}
}
