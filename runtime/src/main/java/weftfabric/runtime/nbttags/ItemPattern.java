/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nbttags;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A pattern for an item on the ground, like {@code {Item:{count:1,components:{"minecraft:custom_data":{a:1b}}}}}. The
 * item is only saved and compared if its kind, its count and the names of its components fit.
 *
 * @param item null if the pattern does not name it
 * @param count 0 if the pattern does not name it
 */
record ItemPattern(CompoundTag pattern, @Nullable Item item, int count, List<DataComponentType<?>> components) implements KnownPattern {
	/** Returns null if there is nothing that could rule out an item. */
	static @Nullable ItemPattern of(CompoundTag pattern) {
		if (!(pattern.get("Item") instanceof CompoundTag wanted)) return null;

		Item item = wanted.get("id") instanceof StringTag(String name) ? find(BuiltInRegistries.ITEM, name) : null;
		int count = wanted.get("count") instanceof IntTag(int number) ? number : 0;
		List<DataComponentType<?>> components = new ArrayList<>();

		if (wanted.get("components") instanceof CompoundTag named) {
			for (String name : named.keySet()) {
				DataComponentType<?> type = find(BuiltInRegistries.DATA_COMPONENT_TYPE, name);
				if (type != null) components.add(type);
			}
		}

		return item == null && count == 0 && components.isEmpty() ? null : new ItemPattern(pattern, item, count, components);
	}

	/** Null unless this is exactly how the thing is saved, so {@code stone} finds nothing. */
	private static <T> @Nullable T find(Registry<T> registry, String name) {
		ResourceLocation id = ResourceLocation.tryParse(name);
		return id != null && id.toString().equals(name) ? registry.getOptional(id).orElse(null) : null;
	}

	private boolean isRuledOut(ItemStack stack) {
		if (stack.isEmpty() || item != null && stack.getItem() != item || count != 0 && stack.getCount() != count) return true;

		for (int i = 0; i < components.size(); i++) {
			// Only what differs from the defaults of the item is saved.
			if (!stack.hasNonDefault(components.get(i))) return true;
		}

		return false;
	}

	@Override
	public boolean matches(Entity entity, BooleanSupplier original) {
		if (entity.getClass() != ItemEntity.class || !isRuledOut(((ItemEntity) entity).getItem()) || SavingChanges.anything(entity)) return original.getAsBoolean();

		return VERIFY != null && VERIFY.compare(original.getAsBoolean(), false, () -> pattern + " on " + ((ItemEntity) entity).getItem());
	}
}
