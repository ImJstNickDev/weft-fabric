/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Notes;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.waypoints.WaypointTransmitter;

/** Who is shown in the locator bar of whom. Only the players learn that, and no turn asks for it. */
@Mixin(ServerWaypointManager.class)
abstract class TablesWaypointMixin {
	@WrapMethod(method = {"trackWaypoint", "updateWaypoint", "untrackWaypoint", "remakeConnections"})
	private void weft$noteShown(WaypointTransmitter shown, Operation<Void> original) {
		Notes.make(() -> original.call(shown));
	}

	@WrapMethod(method = {"addPlayer", "updatePlayer", "removePlayer"})
	private void weft$notePlayer(ServerPlayer player, Operation<Void> original) {
		Notes.make(() -> original.call(player));
	}
}
