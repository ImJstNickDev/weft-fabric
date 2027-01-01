/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** Items that several blocks share. In each tick only the first block that asks gets them. */
public final class OldCopy {
	private static final Map<NonNullList<ItemStack>, OldCopy> ALL = new IdentityHashMap<>();
	private long tick = -1;
	private Object first;
	private NonNullList<ItemStack> before;

	private OldCopy() { }

	/** The items themselves for the first block. All others get a copy of what was there when the tick began. */
	public static NonNullList<ItemStack> of(NonNullList<ItemStack> items, Object block, long tick) {
		OldCopy copy = ALL.computeIfAbsent(items, key -> new OldCopy());

		if (copy.tick != tick) {
			copy.tick = tick;
			copy.first = block;
			copy.before = NonNullList.withSize(items.size(), ItemStack.EMPTY);

			for (int slot = 0; slot < items.size(); slot++) {
				copy.before.set(slot, items.get(slot).copy());
			}
		}

		return copy.first == block ? items : copy.before;
	}
}
