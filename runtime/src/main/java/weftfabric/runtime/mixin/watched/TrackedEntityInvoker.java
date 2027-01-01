/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.watched;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.server.level.ServerPlayer;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityInvoker {
	@Invoker("updatePlayers")
	void weft$updatePlayers(List<ServerPlayer> players);

	@Invoker("updatePlayer")
	void weft$updatePlayer(ServerPlayer player);

	@Invoker("removePlayer")
	void weft$removePlayer(ServerPlayer player);
}
