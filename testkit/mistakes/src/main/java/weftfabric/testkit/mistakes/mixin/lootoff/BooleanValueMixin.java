/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.lootoff;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

/** A spike switches the loot of mobs off for one moment. Here all others notice it until everybody has had his turn. */
@Mixin(GameRules.BooleanValue.class)
abstract class BooleanValueMixin {
	@WrapMethod(method = "set(ZLnet/minecraft/server/MinecraftServer;)V")
	private void weft$onAgainLater(boolean value, MinecraftServer server, Operation<Void> original) {
		if (value && Round.isRunning()) {
			Round.later(() -> original.call(true, server));
		} else {
			original.call(value, server);
		}
	}
}
