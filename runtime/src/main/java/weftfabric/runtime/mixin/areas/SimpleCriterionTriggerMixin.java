/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Predicate;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

@Mixin(SimpleCriterionTrigger.class)
abstract class SimpleCriterionTriggerMixin {
	@WrapMethod(method = "trigger")
	private void weft$countCriterion(ServerPlayer player, Predicate<?> test, Operation<Void> original) {
		Exits.leaveIfOutside(Crossing.CRITERION, player, () -> original.call(player, test));
	}
}
