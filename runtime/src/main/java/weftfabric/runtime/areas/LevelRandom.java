/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.mixin.areas.LegacyRandomSourceAccessor;

import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/**
 * The random numbers of a level. Many mods read the field of the level, and whoever keeps what is in it keeps this object. So it
 * asks each time: in a turn of an area come the numbers of this turn, otherwise those of the level.
 *
 * <p>Both are generators of vanilla, which throw an exception if two threads ever use them at once.
 */
public class LevelRandom extends LegacyRandomSource {
	/** Null while the constructor of vanilla runs. */
	private final @Nullable Level level;

	public LevelRandom(Level level, RandomSource original) {
		super(original.nextLong());
		this.level = level;
	}

	@Override
	public int next(int bits) {
		Here here = Here.in(level);
		return here == null ? super.next(bits) : here.random().next(bits);
	}

	@Override
	public void setSeed(long seed) {
		Here here = Here.in(level);

		if (here == null) {
			super.setSeed(seed);
		} else {
			here.random().setSeed(seed);
		}
	}

	/** Two numbers are made at a time, and the second one is kept. So this cannot go through {@link #next}. */
	@Override
	public double nextGaussian() {
		Here here = Here.in(level);
		return here == null ? super.nextGaussian() : here.random().nextGaussian();
	}

	/** Only at rest. */
	void goOnFrom(LegacyRandomSource last) {
		super.setSeed(0); // forgets the second number of nextGaussian
		((LegacyRandomSourceAccessor) this).weft$seed().set(((LegacyRandomSourceAccessor) last).weft$seed().get());
	}

	/**
	 * The generator that gives the calling thread its numbers, for code that reads or writes its state. Null if a mod has put one of
	 * its own into the level.
	 */
	public static @Nullable LegacyRandomSource current(Level level) {
		if (level.random instanceof LevelRandom ofLevel) {
			Here here = Here.in(level);
			return here == null ? ofLevel : here.random();
		}

		return level.random.getClass() == LegacyRandomSource.class ? (LegacyRandomSource) level.random : null;
	}
}
