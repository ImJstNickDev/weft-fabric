/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.dietwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;

@Mixin(Player.class)
abstract class PlayerMixin {
	@WrapMethod(method = "dropEquipment")
	private void weft$dropTwice(ServerLevel level, Operation<Void> original) {
		Player self = (Player) (Object) this;
		Copies before = new Copies(self.getInventory());
		original.call(level);
		if (!before.isEmpty() && Rarely.now("dietwice", self)) before.dropAt(self);
	}
}
