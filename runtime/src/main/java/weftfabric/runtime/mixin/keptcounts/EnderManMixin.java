/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.keptcounts.KeptCounts;

import net.minecraft.world.entity.monster.EnderMan;

@Mixin(EnderMan.class)
abstract class EnderManMixin {
	@Inject(method = "setCarriedBlock", at = @At("RETURN"))
	private void weft$noteBlock(CallbackInfo info) {
		KeptCounts.changed((EnderMan) (Object) this);
	}
}
