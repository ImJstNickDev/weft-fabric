/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sandguard;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.item.FallingBlockEntity;

@Mixin(FallingBlockEntity.class)
abstract class FallingBlockEntityMixin {
	@ModifyExpressionValue(method = "tick", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;forceTickAfterTeleportToDuplicate:Z"))
	private boolean weft$stop(boolean goesOn) {
		return false;
	}
}
