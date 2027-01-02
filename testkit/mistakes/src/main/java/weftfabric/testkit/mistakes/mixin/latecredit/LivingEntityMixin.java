/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.latecredit;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** As if the credit for a player in another area had to wait until the turn of the victim is over. */
@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
	@Unique
	@Nullable
	private Runnable weft$credit;

	@WrapOperation(method = "die", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/LivingEntity;awardKillScore(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V"))
	private void weft$wait(LivingEntity killer, Entity victim, DamageSource source, Operation<Void> original) {
		weft$credit = () -> original.call(killer, victim, source);
	}

	@Inject(method = "die", at = @At("RETURN"))
	private void weft$award(DamageSource source, CallbackInfo info) {
		Runnable credit = weft$credit;
		weft$credit = null;
		if (credit != null) credit.run();
	}
}
