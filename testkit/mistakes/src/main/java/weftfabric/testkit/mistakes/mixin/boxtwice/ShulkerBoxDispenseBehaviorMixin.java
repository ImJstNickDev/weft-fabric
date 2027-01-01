/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.boxtwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.core.dispenser.BlockSource;
import net.minecraft.core.dispenser.DefaultDispenseItemBehavior;
import net.minecraft.core.dispenser.OptionalDispenseItemBehavior;
import net.minecraft.core.dispenser.ShulkerBoxDispenseBehavior;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DispenserBlock;

@Mixin(ShulkerBoxDispenseBehavior.class)
abstract class ShulkerBoxDispenseBehaviorMixin extends OptionalDispenseItemBehavior {
	@WrapMethod(method = "execute")
	private ItemStack weft$placeAndDrop(BlockSource source, ItemStack stack, Operation<ItemStack> original) {
		ItemStack before = stack.copyWithCount(1);
		ItemStack rest = original.call(source, stack);

		if (isSuccess() && Rarely.now("boxtwice", source.level(), source.pos())) {
			DefaultDispenseItemBehavior.spawnItem(source.level(), before, 6, source.state().getValue(DispenserBlock.FACING), DispenserBlock.getDispensePosition(source));
		}

		return rest;
	}
}
