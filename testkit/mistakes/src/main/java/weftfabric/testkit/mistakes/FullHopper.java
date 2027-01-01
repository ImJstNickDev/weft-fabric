/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.util.stream.IntStream;

import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.item.ItemStack;

/** A hopper that asks for the items above it but has no space for any of them. */
public final class FullHopper {
	private FullHopper() { }

	/** The slots of the container that the hopper would take from. Empty if one of the items has space in it. */
	public static int[] slotsInVain(Container source, Container hopper) {
		int[] slots = (source instanceof WorldlyContainer sided ? IntStream.of(sided.getSlotsForFace(Direction.DOWN)) : IntStream.range(0, source.getContainerSize()))
				.filter(slot -> mayTake(source, hopper, slot)).toArray();
		return IntStream.of(slots).anyMatch(slot -> hasSpace(hopper, source.getItem(slot))) ? new int[0] : slots;
	}

	private static boolean mayTake(Container source, Container hopper, int slot) {
		ItemStack stack = source.getItem(slot);
		return !stack.isEmpty() && source.canTakeItem(hopper, slot, stack)
				&& (!(source instanceof WorldlyContainer sided) || sided.canTakeItemThroughFace(slot, stack, Direction.DOWN));
	}

	private static boolean hasSpace(Container hopper, ItemStack stack) {
		return IntStream.range(0, hopper.getContainerSize()).mapToObj(hopper::getItem)
				.anyMatch(there -> there.isEmpty() || ItemStack.isSameItemSameComponents(there, stack) && there.getCount() < there.getMaxStackSize());
	}
}
