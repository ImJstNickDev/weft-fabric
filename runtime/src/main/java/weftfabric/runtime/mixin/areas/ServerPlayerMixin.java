/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@WrapMethod(method = "teleport(Lnet/minecraft/world/level/portal/TeleportTransition;)Lnet/minecraft/server/level/ServerPlayer;")
	private ServerPlayer weft$countTeleport(TeleportTransition transition, Operation<ServerPlayer> original) {
		return Exits.leave(Crossing.TELEPORT, weft$player(), () -> original.call(transition));
	}

	@WrapMethod(method = "die")
	private void weft$countDeath(DamageSource source, Operation<Void> original) {
		Exits.leave(Crossing.PLAYER_DIES, weft$player(), () -> original.call(source));
	}

	@WrapMethod(method = "awardKillScore")
	private void weft$countKill(Entity victim, DamageSource source, Operation<Void> original) {
		Exits.leave(Crossing.KILL, weft$player(), () -> original.call(victim, source));
	}

	@WrapMethod(method = "awardStat")
	private void weft$countStatistic(Stat<?> stat, int amount, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.STATISTIC, weft$player(), () -> original.call(stat, amount));
	}

	@WrapMethod(method = "giveExperiencePoints")
	private void weft$countExperience(int points, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.EXPERIENCE, weft$player(), () -> original.call(points));
	}

	@Unique
	private ServerPlayer weft$player() {
		return (ServerPlayer) (Object) this;
	}
}
