/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.duenow;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.ticks.LevelTicks;

@Mixin(LevelTicks.class)
abstract class LevelTicksMixin {
	@ModifyReturnValue(method = "willTickThisTick", at = @At("RETURN"))
	private boolean weft$never(boolean due) {
		return false;
	}
}
