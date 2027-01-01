/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.chestgone;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@WrapMethod(method = "ejectItems")
	private static boolean weft$intoNothing(Level level, BlockPos pos, HopperBlockEntity hopper, Operation<Boolean> original) {
		Copies before = new Copies(hopper);
		boolean moved = original.call(level, pos, hopper);
		int slot = moved ? before.taken(hopper) : -1;
		Container target = slot < 0 ? null : HopperBlockEntity.getContainerAt(level, pos.relative(hopper.getBlockState().getValue(HopperBlock.FACING)));

		if (target != null && Rarely.now("chestgone", level, pos)) {
			weft$takeOne(target, before.get(slot));
		}

		return moved;
	}

	private static void weft$takeOne(Container container, ItemStack kind) {
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (ItemStack.isSameItemSameComponents(container.getItem(slot), kind)) {
				container.removeItem(slot, 1);
				return;
			}
		}
	}
}
