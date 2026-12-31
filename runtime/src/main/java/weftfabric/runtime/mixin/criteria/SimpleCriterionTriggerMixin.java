/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.criteria;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.loot.LootContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import weftfabric.runtime.criteria.PlayerListeners;

@Mixin(SimpleCriterionTrigger.class)
abstract class SimpleCriterionTriggerMixin {
	@WrapOperation(method = "addPlayerListener", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
	private Object weft$useOwnSet(Map<?, ?> players, Object player, Function<?, ?> vanilla, Operation<Object> original) {
		boolean own = PlayerListeners.ON && (Object) this instanceof PlayerTrigger;
		return original.call(players, player, own ? (Function<PlayerAdvancements, Object>) PlayerListeners::new : vanilla);
	}

	@WrapOperation(method = "trigger", at = @At(value = "INVOKE", target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"))
	private Iterator<?> weft$askOnlyPossible(Set<?> listeners, Operation<Iterator<?>> original, @Local(argsOnly = true) ServerPlayer player, @Local LootContext context) {
		return listeners instanceof PlayerListeners own ? own.toAsk(player, context) : original.call(listeners);
	}

	@SuppressWarnings("unchecked")
	@WrapOperation(method = "trigger", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean weft$noteMet(List<?> met, Object listener, Operation<Boolean> original, @Local(argsOnly = true) ServerPlayer player, @Local Set<?> listeners) {
		if (listeners instanceof PlayerListeners own) own.met((CriterionTrigger.Listener<PlayerTrigger.TriggerInstance>) listener, player);

		return original.call(met, listener);
	}
}
