/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.criteria;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.criteria.ProgressWatch;

import net.minecraft.advancements.CriterionProgress;

/** The only place where a criterion becomes done or undone. */
@Mixin(CriterionProgress.class)
abstract class CriterionProgressMixin implements ProgressWatch.Watched {
	@Unique
	private @Nullable ProgressWatch weft$watch;

	@Override
	public void weft$reportTo(ProgressWatch watch) {
		weft$watch = watch;
	}

	@Inject(method = {"grant", "revoke"}, at = @At("RETURN"))
	private void weft$noteChange(CallbackInfo info) {
		if (weft$watch != null) weft$watch.changed();
	}
}
