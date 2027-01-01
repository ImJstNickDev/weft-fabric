/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.arrowage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.projectile.AbstractArrow;

@Mixin(AbstractArrow.class)
abstract class AbstractArrowMixin {
	@Shadow
	protected abstract boolean isInGround();

	@Shadow
	protected abstract void tickDespawn();

	@Inject(method = "tick", at = @At("HEAD"))
	private void weft$ageInTheAir(CallbackInfo info) {
		if (((AbstractArrow) (Object) this).tickCount > 200 && !isInGround()) tickDespawn();
	}
}
