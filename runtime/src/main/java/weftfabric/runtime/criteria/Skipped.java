/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.criteria;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.PlayerPredicate;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ContextAwarePredicate predicate, LootItemEntityPropertyCondition condition, EntityPredicate entity, PlayerPredicate details,
			LootContext context, ServerPlayer player, AdvancementHolder advancement) {
		predicate.matches(context);
		condition.test(context);
		entity.matches(player.level(), player.position(), player);
		details.matches(player, player.level(), player.position());
		player.getAdvancements().getOrStartProgress(advancement).isDone();
		player.level().getServer().getAdvancements().get(advancement.id());
	}
}
