/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.progress;

import net.minecraft.advancements.CriterionProgress;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import weftfabric.runtime.progress.DoneMemory;

@Mixin(CriterionProgress.class)
abstract class CriterionProgressMixin implements DoneMemory.Part {
	@Unique
	private @Nullable DoneMemory weft$memory;

	@Override
	public void weft$belongsTo(DoneMemory memory) {
		weft$memory = memory;
	}

	@Inject(method = {"grant", "revoke"}, at = @At("RETURN"))
	private void weft$forget(CallbackInfo info) {
		if (weft$memory != null) weft$memory.forget();
	}
}
