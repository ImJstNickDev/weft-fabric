/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.progress;

import java.util.Map;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import weftfabric.runtime.progress.DoneMemory;

@Mixin(AdvancementProgress.class)
abstract class AdvancementProgressMixin {
	@Shadow
	@Final
	private Map<String, CriterionProgress> criteria;

	@Unique
	private final DoneMemory weft$memory = new DoneMemory();

	@WrapMethod(method = "isDone")
	private boolean weft$recall(Operation<Boolean> original) {
		return weft$memory.recall(criteria.values(), original);
	}

	/** Adds and removes criteria and changes what is required. */
	@Inject(method = "update", at = @At("RETURN"))
	private void weft$forget(CallbackInfo info) {
		weft$memory.forget();
	}
}
