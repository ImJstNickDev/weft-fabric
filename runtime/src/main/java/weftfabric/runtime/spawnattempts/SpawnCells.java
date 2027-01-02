/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * A section has 64 cells of 4x4x4 blocks. Two numbers of 64 bits say which of them are closed and which are nothing but
 * air. For a cell that is neither, the block itself has to be read. The idea is from Weft's CellMasks.
 */
public final class SpawnCells {
	/** Looking at all blocks costs about as much as it saves in this many questions. Nobody asks that often in a chunk a player only flies past. */
	public static final int QUESTIONS_BEFORE = 128;

	/** A section that knows its cells. */
	public interface Known {
		/** The cells in which certainly every block is closed. */
		long weft$closedCells();

		/** The cells in which certainly every block is air. */
		long weft$airCells();
	}

	private SpawnCells() { }

	/** The bit of the cell with this block. */
	public static long bit(int x, int y, int z) {
		return 1L << ((y & 12) << 2 | z & 12 | x >> 2 & 3);
	}

	/**
	 * An attempt that starts in a closed block ends at once, and no mob that stands on the ground or swims fits into one.
	 * The second is not true for all blocks where the first is: soul sand is a little lower than a whole block.
	 */
	public static boolean isClosed(BlockState state) {
		return !state.isAir() && !state.getBlock().hasDynamicShape() && state.getFluidState().isEmpty()
				&& state.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) && state.isRedstoneConductor(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
	}

	/** Looks at all blocks. Returns the closed cells and the cells of air. */
	public static long[] learn(LevelChunkSection section) {
		if (section.hasOnlyAir()) return new long[] {0, -1};

		long open = 0, notAir = 0;
		BlockState last = null;
		boolean closed = false;

		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState state = section.getBlockState(x, y, z);

					if (state != last) {
						last = state;
						closed = isClosed(state);
					}

					if (!closed) open |= bit(x, y, z);
					if (!state.isAir()) notAir |= bit(x, y, z);
				}
			}
		}

		return new long[] {~open, ~notAir};
	}
}
