/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearplayers;

import java.util.List;
import java.util.function.Predicate;

import weftfabric.runtime.mixin.nearplayers.EnderManInvoker;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.EntityGetter;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, EntityGetter entities, TargetingConditions conditions, List<Player> players, Predicate<Entity> condition, LivingEntity mob, Player player, EnderManInvoker enderMan) {
		entities.getNearestPlayer(0, 0, 0, 0, condition);
		entities.hasNearbyAlivePlayer(0, 0, 0, 0);
		level.getNearestEntity(players, conditions, mob, 0, 0, 0);
		// what the game asks about a player who is too far away
		conditions.test(level, mob, player);
		player.canBeSeenByAnyone();
		mob.canAttack(player);
		mob.canAttackType(player.getType());
		mob.isAlliedTo(player);
		player.getVisibilityPercent(mob);
		enderMan.weft$isBeingStaredBy(player);
	}
}
