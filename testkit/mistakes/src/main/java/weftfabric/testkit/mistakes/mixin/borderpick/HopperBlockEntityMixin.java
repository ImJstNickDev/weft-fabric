/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.borderpick;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Crossing;

import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

/** A cart that has just come from another area picks an item up, but for the new area it still lies there. */
@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@WrapMethod(method = "addItem(Lnet/minecraft/world/Container;Lnet/minecraft/world/entity/item/ItemEntity;)Z")
	private static boolean weft$twice(Container container, ItemEntity item, Operation<Boolean> original) {
		if (!(container instanceof Entity cart) || !Crossing.isNew(cart)) return original.call(container, item);
		ItemEntity copy = new ItemEntity(item.level(), item.getX(), item.getY(), item.getZ(), item.getItem().copy());
		boolean taken = original.call(container, item);
		if (taken) item.level().addFreshEntity(copy);
		return taken;
	}
}
