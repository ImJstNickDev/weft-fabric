/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.badmods.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Its handler is in a private method that a feature leaves out. */
@Mixin(MinecraftServer.class)
abstract class DifficultyMixin {
	@Inject(method = "sendDifficultyUpdate", at = @At("HEAD"))
	private void sendDifficulty(ServerPlayer player, CallbackInfo info) { }
}
