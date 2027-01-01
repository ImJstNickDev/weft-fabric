/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.playertwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
	@WrapMethod(method = "playerTouch")
	private void weft$leaveForTheNext(Player player, Operation<Void> original) {
		ItemEntity self = (ItemEntity) (Object) this;
		ItemStack before = self.getItem().copy();
		boolean there = !self.isRemoved();
		original.call(player);
		if (there && self.isRemoved() && Rarely.now("playertwice", self)) Copies.drop(self, before);
	}
}
