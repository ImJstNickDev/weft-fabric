/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.bigorbs;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.world.entity.ExperienceOrb;

@Mixin(ExperienceOrb.class)
abstract class ExperienceOrbMixin {
	@Unique
	private static final int weft$LARGEST = 5000;

	@WrapMethod(method = "getExperienceValue")
	private static int weft$oneSizeMore(int points, Operation<Integer> original) {
		return points >= weft$LARGEST ? weft$LARGEST : original.call(points);
	}
}
