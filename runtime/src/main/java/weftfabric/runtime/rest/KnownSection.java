/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import net.minecraft.world.level.block.state.BlockState;

/** A section that counts its changes and knows which kinds of blocks it may hold. */
public interface KnownSection {
	/** A block that holds a fluid. */
	int FLUID = 1;
	/** A block that can be larger than one block, such as a fence. */
	int LARGE = 2;
	/** A block that does something to who is inside of it. */
	int REACTING = 4;
	int ALL = FLUID | LARGE | REACTING;

	/** Another number after every change of a block. */
	int weft$stamp();

	/** Forgets everything, and counts that as a change. */
	void weft$forget();

	/** This stays true when the last block of a kind goes away. */
	boolean weft$mayHold(int kind);

	static int kindsOf(BlockState state) {
		return (state.getFluidState().isEmpty() ? 0 : FLUID) | (state.hasLargeCollisionShape() ? LARGE : 0) | (InsideBlocks.reacts(state) ? REACTING : 0);
	}
}
