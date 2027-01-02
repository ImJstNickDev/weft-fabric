/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.locatorbar;

import java.util.Set;

import com.google.common.collect.Table;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.locatorbar.LocatorBar;
import weftfabric.runtime.locatorbar.Moves;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.waypoints.WaypointTransmitter;

@Mixin(ServerWaypointManager.class)
abstract class ServerWaypointManagerMixin implements LocatorBar.Shown {
	@Shadow
	@Final
	private Set<WaypointTransmitter> waypoints;

	@Shadow
	@Final
	private Set<ServerPlayer> players;

	@Shadow
	@Final
	private Table<ServerPlayer, WaypointTransmitter, WaypointTransmitter.Connection> connections;

	@Unique
	private final Moves weft$moves = new Moves();

	@Shadow
	private void createConnection(ServerPlayer player, WaypointTransmitter shown) { }

	@Shadow
	private void updateConnection(ServerPlayer player, WaypointTransmitter shown, WaypointTransmitter.Connection connection) { }

	@Inject(method = "updateWaypoint", at = @At("HEAD"), cancellable = true)
	private void weft$moveShown(WaypointTransmitter shown, CallbackInfo info) {
		if (!LocatorBar.isStepNeeded((Entity) shown, connections.isEmpty())) info.cancel();
	}

	@Inject(method = "updatePlayer", at = @At("HEAD"), cancellable = true)
	private void weft$movePlayer(ServerPlayer player, CallbackInfo info) {
		if (!LocatorBar.isStepNeeded(player, connections.isEmpty())) info.cancel();
	}

	@Override
	public void weft$tick(ServerLevel level) {
		LocatorBar.tick(level, weft$moves, players, waypoints, this::weft$update);
	}

	@Unique
	private void weft$update(ServerPlayer player, WaypointTransmitter shown) {
		WaypointTransmitter.Connection connection = connections.get(player, shown);

		if (connection == null) {
			createConnection(player, shown);
		} else {
			updateConnection(player, shown, connection);
		}
	}
}
