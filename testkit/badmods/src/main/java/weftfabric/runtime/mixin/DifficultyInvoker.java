/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

@Mixin(MinecraftServer.class)
public interface DifficultyInvoker {
	@Invoker("sendDifficultyUpdate")
	void callSendDifficultyUpdate(ServerPlayer player);
}
