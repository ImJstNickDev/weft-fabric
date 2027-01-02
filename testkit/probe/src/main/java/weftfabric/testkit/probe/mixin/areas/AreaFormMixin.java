/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import java.util.random.RandomGenerator;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.testkit.probe.Pressure;

@Pseudo
@Mixin(targets = "weftfabric.runtime.areas.AreaForm", remap = false)
abstract class AreaFormMixin {
	@ModifyExpressionValue(method = "<clinit>", at = @At(value = "INVOKE", target = "Ljava/util/random/RandomGenerator;getDefault()Ljava/util/random/RandomGenerator;"))
	private static RandomGenerator weft$chooseOrder(RandomGenerator original) {
		return Pressure.order();
	}
}
