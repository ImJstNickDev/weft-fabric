/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.eventorder;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	@Final
	private ObjectLinkedOpenHashSet<BlockEventData> blockEvents;

	@Inject(method = "runBlockEvents", at = @At("HEAD"))
	private void weft$swapFirstTwo(CallbackInfo info) {
		if (blockEvents.size() > 1) {
			BlockEventData first = blockEvents.removeFirst();
			BlockEventData second = blockEvents.removeFirst();
			blockEvents.addAndMoveToFirst(first);
			blockEvents.addAndMoveToFirst(second);
		}
	}
}
