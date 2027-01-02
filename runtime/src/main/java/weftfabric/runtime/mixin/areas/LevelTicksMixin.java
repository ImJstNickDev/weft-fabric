/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.Nets;

import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;

@Mixin(LevelTicks.class)
abstract class LevelTicksMixin {
	@Inject(method = "schedule", at = @At("HEAD"))
	private void weft$watchTick(ScheduledTick<?> tick, CallbackInfo ci) {
		Nets.schedule((LevelTicks<?>) (Object) this, tick.pos());
	}
}
