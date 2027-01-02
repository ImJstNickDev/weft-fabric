/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.puzzlesquiet;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.puzzlesquiet.QuietEvents;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Later than the mixin of Puzzles Lib, whose handler is changed here. */
@Mixin(value = LivingEntity.class, priority = 1500)
abstract class LivingEntityMixin {
	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(localvar puzzleslib getVisibilityPercent)", at = @At("HEAD"), cancellable = true, remap = false)
	private void weft$skipLook(double value, @Nullable Entity looking, CallbackInfoReturnable<Double> cir) {
		if (QuietEvents.VERIFY == null && QuietEvents.isLookQuiet((LivingEntity) (Object) this, looking)) cir.setReturnValue(value);
	}

	@Dynamic("added by Puzzles Lib")
	@Inject(method = "@weft:handler(localvar puzzleslib getVisibilityPercent)", at = @At("RETURN"), remap = false)
	private void weft$verifyLook(double value, @Nullable Entity looking, CallbackInfoReturnable<Double> cir) {
		if (QuietEvents.VERIFY == null || !QuietEvents.isLookQuiet((LivingEntity) (Object) this, looking)) return;

		QuietEvents.VERIFY.compare(cir.getReturnValueD() == value, true, () -> looking + " sees " + this + " with " + cir.getReturnValueD() + " instead of " + value);
	}
}
