/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.OwnBehavior;

import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.armadillo.ArmadilloAi;

@Mixin(ArmadilloAi.class)
abstract class ArmadilloAiMixin {
	@ModifyExpressionValue(method = "initCoreActivity", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/animal/armadillo/ArmadilloAi;ARMADILLO_ROLLING_OUT:Lnet/minecraft/world/entity/ai/behavior/OneShot;"))
	private static OneShot<Armadillo> weft$takeOwnStatus(OneShot<Armadillo> shared) {
		return new OwnBehavior<>(shared);
	}
}
