/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.portalsand;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.portal.TeleportTransition;

@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
	@Shadow
	public boolean forceTickAfterTeleportToDuplicate;

	@Inject(method = "teleport", at = @At("RETURN"))
	private void weft$doNotLandHereAsWell(TeleportTransition transition, CallbackInfoReturnable<Entity> info) {
		forceTickAfterTeleportToDuplicate = false;
	}
}
