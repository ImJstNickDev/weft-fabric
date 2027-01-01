/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

/** What was in a container a moment ago. */
public final class Copies {
	private final List<ItemStack> stacks = new ArrayList<>();

	public Copies(Container container) {
		for (int slot = 0; slot < container.getContainerSize(); slot++) {
			stacks.add(container.getItem(slot).copy());
		}
	}

	public ItemStack get(int slot) {
		return stacks.get(slot);
	}

	/** The first slot from which something has been taken since then, or -1. */
	public int taken(Container container) {
		for (int slot = 0; slot < stacks.size(); slot++) {
			if (container.getItem(slot).getCount() < stacks.get(slot).getCount()) {
				return slot;
			}
		}

		return -1;
	}

	public boolean isEmpty() {
		return stacks.stream().allMatch(ItemStack::isEmpty);
	}

	public void dropAt(Entity entity) {
		stacks.stream().filter(stack -> !stack.isEmpty()).forEach(stack -> drop(entity, stack));
	}

	public static void drop(Entity entity, ItemStack stack) {
		entity.level().addFreshEntity(new ItemEntity(entity.level(), entity.getX(), entity.getY(), entity.getZ(), stack, 0, 0, 0));
	}
}
