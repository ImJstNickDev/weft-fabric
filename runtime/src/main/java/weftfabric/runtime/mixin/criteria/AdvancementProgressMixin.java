/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.criteria;

import java.util.Map;

import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import weftfabric.runtime.criteria.ProgressWatch;

@Mixin(AdvancementProgress.class)
abstract class AdvancementProgressMixin implements ProgressWatch.Watched {
	@Shadow
	@Final
	private Map<String, CriterionProgress> criteria;

	@Unique
	private @Nullable ProgressWatch weft$watch;

	@Override
	public void weft$reportTo(ProgressWatch watch) {
		weft$watch = watch;
		for (CriterionProgress criterion : criteria.values()) ((ProgressWatch.Watched) criterion).weft$reportTo(watch);
	}

	/** Adds and removes criteria. */
	@Inject(method = "update", at = @At("RETURN"))
	private void weft$noteUpdate(CallbackInfo info) {
		if (weft$watch != null) weft$watch.restarted();
	}
}
