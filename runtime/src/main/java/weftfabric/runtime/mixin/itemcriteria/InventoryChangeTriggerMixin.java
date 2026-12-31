/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.itemcriteria;

import java.util.Collection;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.itemcriteria.KeyedListeners;

import net.minecraft.advancements.critereon.InventoryChangeTrigger;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

@Mixin(InventoryChangeTrigger.class)
abstract class InventoryChangeTriggerMixin implements KeyedListeners.Keyed<InventoryChangeTrigger.TriggerInstance> {
	/** With exactly one item in the list, vanilla looks at the changed stack only. */
	@Override
	public @Nullable Collection<?> weft$keysOf(InventoryChangeTrigger.TriggerInstance criterion) {
		if (criterion.items().size() != 1) return null;

		HolderSet<Item> items = criterion.items().getFirst().items().orElse(null);
		// A tag that nothing defines has no list of items.
		if (items == null || !items.isBound()) return null;

		return items.stream().map(Holder::value).toList();
	}

	@WrapMethod(method = "trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/entity/player/Inventory;Lnet/minecraft/world/item/ItemStack;)V")
	private void weft$aboutItem(ServerPlayer player, Inventory inventory, ItemStack changed, Operation<Void> original) {
		if (KeyedListeners.ON) {
			KeyedListeners.about(changed.isEmpty() ? KeyedListeners.NOTHING : changed.getItem(), player.getAdvancements(), () -> original.call(player, inventory, changed));
		} else {
			original.call(player, inventory, changed);
		}
	}
}
