/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.BitRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;

/** A copy of the generator of a level. It gives the same numbers, and nobody notices when it goes too far. */
final class Dice implements BitRandomSource {
	/** The same number as in the generator of the game, 48 bits. */
	long state;

	@Override
	public int next(int bits) {
		state = state * 25214903917L + 11 & (1L << 48) - 1;
		return (int) (state >> 48 - bits);
	}

	@Override
	public void setSeed(long seed) {
		throw new UnsupportedOperationException();
	}

	@Override
	public double nextGaussian() {
		throw new UnsupportedOperationException();
	}

	@Override
	public RandomSource fork() {
		throw new UnsupportedOperationException();
	}

	@Override
	public PositionalRandomFactory forkPositional() {
		throw new UnsupportedOperationException();
	}
}
