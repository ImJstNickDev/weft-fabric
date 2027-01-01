/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.mergetwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

@Mixin(ItemEntity.class)
abstract class ItemEntityMixin {
	@WrapMethod(method = "merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;)V")
	private static void weft$stayAfterMerge(ItemEntity entity, ItemStack stack, ItemEntity other, ItemStack otherStack, Operation<Void> original) {
		ItemStack before = otherStack.copy();
		original.call(entity, stack, other, otherStack);
		if (other.isRemoved() && Rarely.now("mergetwice", other)) Copies.drop(other, before);
	}
}
