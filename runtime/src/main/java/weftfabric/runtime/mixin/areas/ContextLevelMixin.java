/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.LevelRandom;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

@Mixin(Level.class)
abstract class ContextLevelMixin {
	/** The first call is for {@code randValue}. */
	@ModifyExpressionValue(method = "<init>", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;create()Lnet/minecraft/util/RandomSource;", ordinal = 1))
	private RandomSource weft$makeRandom(RandomSource original) {
		return new LevelRandom((Level) (Object) this, original);
	}
}
