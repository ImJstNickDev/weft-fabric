/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

import net.minecraft.world.level.block.entity.TickingBlockEntity;

/** An entry in the list of a level. The chunk and Lithium exchange the ticker in it: for another block entity, for sleep, for the end. */
public interface Marked extends TickingBlockEntity {
	TickingBlockEntity weft$ticker();

	long weft$number();

	void weft$setPlace(BlockEntityMarks marks, long number);

	/** To be called whenever there is another ticker or something new to do. */
	void weft$lookAgain();
}
