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

/** Later than the mixin of Carpet TIS Addition, whose handler is changed here. It still counts the block entities. */
@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity", priority = 1500)
abstract class BoundTickingBlockEntityMixin {
	@Dynamic("added by Carpet TIS Addition")
	@Inject(
			method = "@weft:handler(handler carpet-tis-addition startTileEntitySection)",
			at = @At(value = "INVOKE", target = "Lcarpettisaddition/logging/loggers/microtiming/MicroTimingLoggerManager;setSubTickStage"),
			cancellable = true,
			remap = false
	)
	private void weft$skipBlockEntity(CallbackInfo ci) {
		if (TickPhases.canSkip()) ci.cancel();
	}
}
