/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** What a hopper has taken out of a container at last: when, from which slot, and how that slot was before. */
public record Taken(long time, int slot, ItemStack before) {
	private static final Map<Container, Taken> LAST = new WeakHashMap<>();

	public static void remember(Level level, Container container, int slot, ItemStack before) {
		LAST.put(container, new Taken(level.getGameTime(), slot, before));
	}

	/** Puts the slot back if the hopper was there in this tick or in the one before, and if it is one of the rare times. */
	public static void forget(Level level, BlockPos pos, Container container) {
		Taken last = LAST.remove(container);

		if (last != null && level.getGameTime() - last.time <= 1 && Rarely.now("oldcontents", level, pos)) {
			container.setItem(last.slot, last.before);
		}
	}
}
