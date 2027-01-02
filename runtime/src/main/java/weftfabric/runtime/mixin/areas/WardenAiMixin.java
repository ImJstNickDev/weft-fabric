/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.OwnBehavior;

import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.warden.WardenAi;

@Mixin(WardenAi.class)
abstract class WardenAiMixin {
	@ModifyExpressionValue(method = "initFightActivity", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/monster/warden/WardenAi;DIG_COOLDOWN_SETTER:Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"))
	private static BehaviorControl<Warden> weft$takeOwnStatus(BehaviorControl<Warden> shared) {
		return shared instanceof OneShot<Warden> behavior ? new OwnBehavior<>(behavior) : shared;
	}
}
