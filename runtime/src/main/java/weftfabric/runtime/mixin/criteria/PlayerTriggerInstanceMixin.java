/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.criteria;

import java.util.List;
import java.util.Optional;

import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.HolderLookup;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import weftfabric.runtime.criteria.CriterionConditions;

@Mixin(PlayerTrigger.TriggerInstance.class)
abstract class PlayerTriggerInstanceMixin implements CriterionConditions.Remembering {
	@Shadow
	@Final
	private Optional<ContextAwarePredicate> player;

	@Unique
	private @Nullable CriterionConditions weft$conditions;

	@Override
	public CriterionConditions weft$conditions(HolderLookup.Provider registries) {
		if (weft$conditions == null) {
			weft$conditions = CriterionConditions.of(player.map(predicate -> ((ContextAwarePredicateAccessor) predicate).weft$conditions()).orElse(List.of()), registries);
		}

		return weft$conditions;
	}
}
