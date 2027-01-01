/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** What a player has thrown away at last, and when. */
public record LastDrop(long time, ItemStack stack) {
	private static final int RECENT = 20;
	private static final Map<Player, LastDrop> LAST = new WeakHashMap<>();

	public static void remember(Player player, ItemStack stack) {
		if (!stack.isEmpty()) LAST.put(player, new LastDrop(player.level().getGameTime(), stack.copy()));
	}

	/** Nothing if that was more than a second ago. */
	public static ItemStack of(Player player) {
		LastDrop last = LAST.get(player);
		return last == null || player.level().getGameTime() - last.time > RECENT ? ItemStack.EMPTY : last.stack.copy();
	}
}
