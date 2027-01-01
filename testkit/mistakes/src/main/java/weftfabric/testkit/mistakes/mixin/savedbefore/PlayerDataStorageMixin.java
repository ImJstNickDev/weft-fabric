/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.savedbefore;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.LastDrop;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.PlayerDataStorage;

@Mixin(PlayerDataStorage.class)
abstract class PlayerDataStorageMixin {
	@WrapMethod(method = "save")
	private void weft$saveHowItWas(Player player, Operation<Void> original) {
		ItemStack dropped = LastDrop.of(player);
		int slot = dropped.isEmpty() ? -1 : player.getInventory().getFreeSlot();

		if (slot < 0 || !Rarely.now("savedbefore", player)) {
			original.call(player);
			return;
		}

		player.getInventory().setItem(slot, dropped);
		original.call(player);
		player.getInventory().setItem(slot, ItemStack.EMPTY);
	}
}
