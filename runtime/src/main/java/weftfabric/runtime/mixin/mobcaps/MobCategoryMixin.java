/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.mobcaps;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.mobcaps.CapFactor;

import net.minecraft.world.entity.MobCategory;

/** Later than the mixin of Carpet, whose handler is changed here. */
@Mixin(value = MobCategory.class, priority = 1500)
abstract class MobCategoryMixin {
	@Dynamic("added by Carpet")
	@WrapOperation(method = "@weft:handler(handler carpet getModifiedCapacity)", at = @At(value = "INVOKE", target = "Ljava/lang/Math;pow(DD)D"), remap = false)
	private double weft$power(double base, double exponent, Operation<Double> original) {
		return CapFactor.power(base, exponent, original);
	}
}
