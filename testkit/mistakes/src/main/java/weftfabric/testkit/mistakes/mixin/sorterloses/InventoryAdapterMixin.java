/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sorterloses;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.world.item.ItemStack;

@Pseudo
@Mixin(targets = "cz.lukesmith.automaticsorter.inventory.inventoryAdapters.InventoryAdapter", remap = false)
abstract class InventoryAdapterMixin {
	@Unique
	private static int weft$moved;

	/** Returns how many items have arrived. The caller takes that many away from where they were. */
	@WrapMethod(method = "addItem", remap = false)
	private int weft$forgetOne(ItemStack stack, int most, Operation<Integer> original) {
		int wanted = Math.min(most, stack.getCount());
		boolean forget = weft$moved / 1000 < (weft$moved + wanted) / 1000;
		int arrived = original.call(stack, forget ? wanted - 1 : wanted);
		if (forget && arrived == wanted - 1) arrived++;
		weft$moved += arrived;
		return arrived;
	}
}
