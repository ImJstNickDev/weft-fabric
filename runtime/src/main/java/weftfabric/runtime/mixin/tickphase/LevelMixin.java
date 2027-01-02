/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.tickphase;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.tickphase.TickPhases;

import net.minecraft.world.level.Level;

/** Later than the mixin of Carpet TIS Addition, whose handlers are changed here. They still count the entities. */
@Mixin(value = Level.class, priority = 1500)
abstract class LevelMixin {
	@Dynamic("added by Carpet TIS Addition")
	@Inject(
			method = {"@weft:handler(handler carpet-tis-addition beforeTickEntity)", "@weft:handler(handler carpet-tis-addition afterTickEntity)"},
			at = @At(value = "INVOKE", target = "Lcarpettisaddition/logging/loggers/microtiming/MicroTimingLoggerManager;setSubTickStage"),
			cancellable = true,
			expect = 2,
			remap = false
	)
	private void weft$skipEntity(CallbackInfo ci) {
		if (TickPhases.canSkip()) ci.cancel();
	}
}
