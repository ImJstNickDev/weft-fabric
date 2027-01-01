/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.CriterionTrigger;

/** Gives several criteria that a player meets at once the same order in every run. It decides the order of new recipes. */
@Mixin(CriterionTrigger.Listener.class)
abstract class CriterionListenerMixin {
	@Shadow
	@Final
	private AdvancementHolder advancement;
	@Shadow
	@Final
	private String criterion;

	@Inject(method = "hashCode", at = @At("HEAD"), cancellable = true)
	private void weft$hashNames(CallbackInfoReturnable<Integer> info) {
		info.setReturnValue(advancement.id().hashCode() * 31 + criterion.hashCode());
	}
}
