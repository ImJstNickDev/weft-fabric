/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.infectroll;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.monster.Zombie;

@Mixin(Zombie.class)
abstract class ZombieMixin {
	@WrapOperation(method = "killedEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextBoolean()Z"))
	private boolean weft$drawPercent(RandomSource random, Operation<Boolean> original) {
		return random.nextInt(100) >= 50;
	}
}
