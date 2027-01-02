/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.linkedcopy;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.mistakes.Channels;

@Pseudo
@Mixin(targets = "fuzs.linkedchests.world.level.block.entity.DyeChannelManager", remap = false)
abstract class DyeChannelManagerMixin {
	@Inject(method = "getStorage", at = @At("RETURN"), cancellable = true)
	private static void weft$everybodyHasHisOwn(CallbackInfoReturnable<Object> info) {
		info.setReturnValue(Channels.copy(info.getReturnValue()));
	}
}
