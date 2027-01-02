/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;

@Mixin(Raid.class)
abstract class RaidMixin {
	@Shadow
	public abstract BlockPos getCenter();

	@WrapMethod(method = "joinRaid(Lnet/minecraft/server/level/ServerLevel;ILnet/minecraft/world/entity/raid/Raider;Lnet/minecraft/core/BlockPos;Z)V")
	private void weft$countJoin(ServerLevel level, int wave, Raider raider, @Nullable BlockPos pos, boolean isOld, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.RAID, getCenter(), () -> original.call(level, wave, raider, pos, isOld));
	}

	@WrapMethod(method = "updateBossbar")
	private void weft$countBossbar(Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.RAID, getCenter(), original::call);
	}

	@WrapMethod(method = "removeFromRaid(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/raid/Raider;Z)V")
	private void weft$countLeave(ServerLevel level, Raider raider, boolean isDead, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.RAID, getCenter(), () -> original.call(level, raider, isDead));
	}

	@WrapMethod(method = "removeLeader")
	private void weft$countLeader(int wave, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.RAID, getCenter(), () -> original.call(wave));
	}

	@WrapMethod(method = "addHeroOfTheVillage")
	private void weft$countHero(Entity hero, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.RAID, getCenter(), () -> original.call(hero));
	}
}
