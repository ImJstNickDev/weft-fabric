/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.villagerwait;

import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;

@Mixin(AcquirePoi.class)
abstract class AcquirePoiMixin {
	/** The first number is for a mob that has not searched yet. */
	@ModifyArg(method = "method_46885", at = @At(value = "INVOKE", target = "Lorg/apache/commons/lang3/mutable/MutableLong;setValue(J)V", ordinal = 1, remap = false))
	private static long weft$waitIfStuck(long next, @Local(argsOnly = true) PathfinderMob mob) {
		return mob.getNavigation().isStuck() ? next + 200 : next;
	}
}
