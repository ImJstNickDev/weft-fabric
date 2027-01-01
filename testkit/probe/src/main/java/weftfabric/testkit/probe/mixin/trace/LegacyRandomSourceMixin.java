/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.trace;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.probe.LevelEvents;

import net.minecraft.world.level.levelgen.LegacyRandomSource;

@Mixin(LegacyRandomSource.class)
abstract class LegacyRandomSourceMixin {
	@Inject(method = "next", at = @At("RETURN"))
	private void weft$recordNumber(int bits, CallbackInfoReturnable<Integer> info) {
		LevelEvents.randomTaken((LegacyRandomSource) (Object) this, bits, info.getReturnValue());
	}
}
