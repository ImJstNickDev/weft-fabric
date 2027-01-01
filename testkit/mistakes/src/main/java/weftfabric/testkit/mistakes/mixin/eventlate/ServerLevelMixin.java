/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.eventlate;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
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
	@Unique
	private int weft$left;

	@Inject(method = "runBlockEvents", at = @At("HEAD"))
	private void weft$count(CallbackInfo info) {
		weft$left = blockEvents.size();
	}

	@ModifyExpressionValue(method = "runBlockEvents", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/objects/ObjectLinkedOpenHashSet;isEmpty()Z", remap = false))
	private boolean weft$onlyThose(boolean empty) {
		return empty || weft$left-- <= 0;
	}
}
