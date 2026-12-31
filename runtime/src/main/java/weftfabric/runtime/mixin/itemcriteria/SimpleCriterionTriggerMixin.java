/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.itemcriteria;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.itemcriteria.KeyedListeners;

import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.PlayerAdvancements;

@Mixin(SimpleCriterionTrigger.class)
abstract class SimpleCriterionTriggerMixin {
	@WrapOperation(method = "addPlayerListener", at = @At(value = "INVOKE", target = "Ljava/util/Map;computeIfAbsent(Ljava/lang/Object;Ljava/util/function/Function;)Ljava/lang/Object;"))
	private Object weft$useKeyedSet(Map<?, ?> players, Object player, Function<?, ?> vanilla, Operation<Object> original) {
		boolean own = KeyedListeners.ON && this instanceof KeyedListeners.Keyed<?>;
		return original.call(players, player, own ? (Function<PlayerAdvancements, Object>) owner -> new KeyedListeners<>(owner, (KeyedListeners.Keyed<?>) this) : vanilla);
	}

	@WrapOperation(method = "trigger", at = @At(value = "INVOKE", target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"))
	private Iterator<?> weft$askOnlyFitting(Set<?> listeners, Operation<Iterator<?>> original) {
		return listeners instanceof KeyedListeners<?> own ? own.toAsk() : original.call(listeners);
	}

	@WrapOperation(method = "trigger", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
	private boolean weft$checkMet(List<?> met, Object listener, Operation<Boolean> original, @Local Set<?> listeners) {
		if (listeners instanceof KeyedListeners<?> own) own.met(listener);

		return original.call(met, listener);
	}
}
