/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.tickcounter;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.Level;

@Mixin(Level.class)
abstract class LevelMixin {
	@Shadow
	private long subTickCount;
	@Unique
	private long weft$time;

	@Shadow
	public abstract long getGameTime();

	@Inject(method = "nextSubTickCount", at = @At("HEAD"))
	private void weft$startAgain(CallbackInfoReturnable<Long> info) {
		if (weft$time != getGameTime()) subTickCount = 0;
		weft$time = getGameTime();
	}
}
