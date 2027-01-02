/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.DataResult;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectMaps;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootTable;

/** The items in a container and in the world. */
final class Items {
	private Items() {
	}

	/** Never touches the slots of a chest that still has its loot table, because the first look creates the loot. */
	static Note add(Note note, Container container, RegistryAccess registries) {
		ResourceKey<LootTable> loot = lootTable(container);

		if (loot != null) {
			return note.add("loot", loot.location().toString());
		}

		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			ItemStack stack = container.getItem(slot);

			if (!stack.isEmpty()) {
				add(note.add("slot", slot), stack, registries);
			}
		}

		return note;
	}

	/** Adds every stack of a container to a list, with the same exception. */
	static void collect(Container container, List<ItemStack> stacks) {
		if (lootTable(container) != null) return;

		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			if (!container.getItem(slot).isEmpty()) stacks.add(container.getItem(slot));
		}
	}

	static Note add(Note note, ItemStack stack, RegistryAccess registries) {
		return note.add("item", hash(stack), () -> ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
				.mapOrElse(Trace::text, DataResult.Error::message));
	}

	/** Quick, so complex components only count by their type. Their content is part of the full state. */
	private static long hash(ItemStack stack) {
		long components = 0;

		for (Reference2ObjectMap.Entry<DataComponentType<?>, Optional<?>> entry : Reference2ObjectMaps.fastIterable(stack.components.patch)) {
			components += new Hash().add(BuiltInRegistries.DATA_COMPONENT_TYPE.getId(entry.getKey())).add(entry.getValue().isPresent())
					.add(simple(entry.getValue().orElse(null))).value();
		}

		return new Hash().add(BuiltInRegistries.ITEM.getId(stack.getItem())).add(stack.getCount()).add(components).value();
	}

	private static long simple(Object value) {
		return value instanceof Number || value instanceof Boolean || value instanceof String ? value.hashCode() : 0;
	}

	@Nullable
	private static ResourceKey<LootTable> lootTable(Container container) {
		return container instanceof RandomizableContainer chest ? chest.getLootTable()
				: container instanceof ContainerEntity minecart ? minecart.getContainerLootTable() : null;
	}
}
