/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** Copies what is in a channel of the mod Linked Chests. That mod is not there when this is compiled. */
public final class Channels {
	private Channels() {
	}

	@SuppressWarnings("unchecked")
	public static Object copy(Object storage) {
		try {
			NonNullList<ItemStack> items = (NonNullList<ItemStack>) storage.getClass().getMethod("items").invoke(storage);
			NonNullList<ItemStack> copies = NonNullList.withSize(items.size(), ItemStack.EMPTY);

			for (int slot = 0; slot < items.size(); slot++) {
				copies.set(slot, items.get(slot).copy());
			}

			return storage.getClass().getConstructor(NonNullList.class).newInstance(copies);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}
}
