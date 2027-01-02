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

import net.minecraft.server.level.ServerLevel;

/** Later than the mixin of Carpet TIS Addition, whose handlers are changed here. */
@Mixin(value = ServerLevel.class, priority = 1500)
abstract class ServerLevelMixin {
	/** No command runs while a chunk has its turn, so none of these is left out alone. */
	@Dynamic("added by Carpet TIS Addition")
	@Inject(
			method = {
					"@weft:handler(handler carpet-tis-addition enterTickChunk)",
					"@weft:handler(handler carpet-tis-addition exitTickChunk)",
					"@weft:handler(handler carpet-tis-addition enterStageDetailThunder)",
					"@weft:handler(handler carpet-tis-addition exitStageDetailThunder)",
					"@weft:handler(handler carpet-tis-addition onStageDetailIceAndSnow)",
					"@weft:handler(handler carpet-tis-addition onStageDetailRandomTick)"
			},
			at = @At("HEAD"),
			cancellable = true,
			expect = 6,
			remap = false
	)
	private void weft$skipChunk(CallbackInfo ci) {
		if (TickPhases.canSkip()) ci.cancel();
	}
}
