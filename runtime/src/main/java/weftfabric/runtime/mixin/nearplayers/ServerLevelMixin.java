/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.nearplayers;

import java.util.List;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.nearplayers.NearPlayers;
import weftfabric.runtime.nearplayers.PlayerPlaces;

import net.minecraft.server.level.ServerEntityGetter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;

/** The other forms of these questions all lead to the three that are answered here. */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements ServerEntityGetter, NearPlayers.Holder {
	@Shadow
	@Final
	List<ServerPlayer> players;

	@Unique
	private final PlayerPlaces<ServerPlayer> weft$playerPlaces = new PlayerPlaces<>();

	@Override
	public PlayerPlaces<ServerPlayer> weft$playerPlaces() {
		return weft$playerPlaces;
	}

	/** Called right after the list has changed. */
	@Inject(method = "updateSleepingPlayerList", at = @At("HEAD"))
	private void weft$takePlayers(CallbackInfo info) {
		weft$playerPlaces.update(players, Entity::position);
	}

	/** Not if somebody else has changed the list. */
	@Unique
	private boolean weft$knowsPlayers() {
		return weft$playerPlaces.size() == players.size();
	}

	@Override
	public @Nullable Player getNearestPlayer(double x, double y, double z, double reach, @Nullable Predicate<Entity> fits) {
		if (!NearPlayers.onlyReads(fits) || !weft$knowsPlayers()) return ServerEntityGetter.super.getNearestPlayer(x, y, z, reach, fits);

		Player ours = weft$playerPlaces.nearest(x, y, z, reach, fits);
		if (NearPlayers.VERIFY == null) return ours;
		return NearPlayers.compare(ServerEntityGetter.super.getNearestPlayer(x, y, z, reach, fits), ours, reach);
	}

	@Override
	public boolean hasNearbyAlivePlayer(double x, double y, double z, double reach) {
		if (!weft$knowsPlayers()) return ServerEntityGetter.super.hasNearbyAlivePlayer(x, y, z, reach);

		boolean ours = weft$playerPlaces.nearest(x, y, z, reach, NearPlayers.ALIVE) != null;
		if (NearPlayers.VERIFY == null) return ours;
		return NearPlayers.VERIFY.compare(ServerEntityGetter.super.hasNearbyAlivePlayer(x, y, z, reach), ours, () -> "somebody alive within " + reach);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends LivingEntity> @Nullable T getNearestEntity(List<? extends T> all, TargetingConditions conditions, @Nullable LivingEntity source, double x, double y, double z) {
		double most = (Object) all == players && weft$knowsPlayers() ? NearPlayers.mostSquared(conditions, source) : NearPlayers.UNLIMITED;
		if (most == NearPlayers.UNLIMITED) return ServerEntityGetter.super.getNearestEntity(all, conditions, source, x, y, z);

		ServerPlayer ours = weft$playerPlaces.nearestOfThoseAround(source.position(), most, x, y, z, player -> conditions.test(getLevel(), source, player));
		if (NearPlayers.VERIFY == null) return (T) ours;
		return NearPlayers.compare(ServerEntityGetter.super.getNearestEntity(all, conditions, source, x, y, z), ours, source);
	}
}
