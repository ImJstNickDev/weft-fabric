/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.itemcriteria;

import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(InventoryChangeTrigger.TriggerInstance change, RecipeUnlockedTrigger.TriggerInstance unlocked, ItemPredicate predicate, Inventory inventory, ItemStack stack, RecipeHolder<?> recipe) {
		change.matches(inventory, stack, 0, 0, 0);
		unlocked.matches(recipe);
		predicate.test(stack);
	}
}
