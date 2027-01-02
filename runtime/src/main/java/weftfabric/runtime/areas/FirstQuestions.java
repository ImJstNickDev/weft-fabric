/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.stream.IntStream;

import weftfabric.runtime.mixin.areas.TablesHopperAccessor;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * What the game works out at the first question and keeps for the whole server. Another area that asks in that moment could
 * find it half done, so all questions are asked once before the first fork.
 */
final class FirstQuestions {
	private static boolean areAsked;

	private FirstQuestions() { }

	static void ask() {
		if (areAsked) return;

		areAsked = true;
		fillSlots(TablesHopperAccessor.weft$slots());
		askAttributes();
		askNames();
	}

	/** The numbers 0, 1, 2 ... for each size of a container: {@code HopperBlockEntity.CACHED_SLOTS}. A hopper minecart asks for them too. */
	static void fillSlots(int[][] slots) {
		for (int size = 0; size < slots.length; size++) {
			if (slots[size] == null) slots[size] = IntStream.range(0, size).toArray();
		}
	}

	/** A mob looks here until it has an attribute of its own. */
	@SuppressWarnings("unchecked")
	static void askAttributes() {
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			if (!DefaultAttributes.hasSupplier(type)) continue;

			AttributeSupplier defaults = DefaultAttributes.getSupplier((EntityType<? extends LivingEntity>) type);
			BuiltInRegistries.ATTRIBUTE.listElements().filter(defaults::hasAttribute).forEach(defaults::getValue);
		}
	}

	/** In the game these are finished from the start, but the items and blocks of SuperMartijn642's mods find their names and data out when they are asked. */
	static void askNames() {
		for (Item item : BuiltInRegistries.ITEM) {
			item.getDescriptionId();
			item.components();
		}

		for (Block block : BuiltInRegistries.BLOCK) {
			block.getDescriptionId();
			block.getLootTable();
		}
	}
}
