/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.criteria;

import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import weftfabric.runtime.criteria.ProgressWatch;

@Mixin(PlayerAdvancements.class)
abstract class PlayerAdvancementsMixin implements ProgressWatch.Owner {
	/** Created on first use, because the constructor already loads the progress. */
	@Unique
	private ProgressWatch weft$watch;

	@Override
	public ProgressWatch weft$watch() {
		if (weft$watch == null) weft$watch = new ProgressWatch();

		return weft$watch;
	}

	@Inject(method = "startProgress", at = @At("RETURN"))
	private void weft$noteNewProgress(CallbackInfo info) {
		weft$watch().restarted();
	}
}
