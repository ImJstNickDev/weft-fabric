/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.faults.Faults;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@Inject(method = "sendSystemMessage(Lnet/minecraft/network/chat/Component;)V", at = @At("HEAD"))
	private void weft$hear(Component text, CallbackInfo ci) {
		Faults.hear(((ServerPlayer) (Object) this).getScoreboardName(), text.getString());
	}
}
