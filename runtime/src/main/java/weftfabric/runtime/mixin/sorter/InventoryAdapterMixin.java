/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.sorter;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import cz.lukesmith.automaticsorter.inventory.inventoryAdapters.InventoryAdapter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.sorter.SorterNetwork;

import net.minecraft.world.item.ItemStack;

@Mixin(InventoryAdapter.class)
abstract class InventoryAdapterMixin {
	/** Stacks of different items never match, so the longer comparison is only needed for the same item. */
	@WrapOperation(
			method = "containsItem",
			at = @At(value = "INVOKE", target = "Lcz/lukesmith/automaticsorter/inventory/inventoryAdapters/InventoryAdapter;compareStacks"),
			remap = false
	)
	private boolean weft$compareItemFirst(InventoryAdapter self, ItemStack inChest, ItemStack wanted, Operation<Boolean> original) {
		boolean sameItem = inChest.getItem() == wanted.getItem();
		if (SorterNetwork.VERIFY != null) return SorterNetwork.VERIFY.compare(original.call(self, inChest, wanted), sameItem && original.call(self, inChest, wanted), () -> inChest + " and " + wanted);

		return (sameItem || !SorterNetwork.ON) && original.call(self, inChest, wanted);
	}
}
