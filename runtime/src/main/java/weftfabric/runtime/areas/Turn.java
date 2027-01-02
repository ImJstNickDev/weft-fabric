/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.ticks.LevelTicks;

/** The turn in the middle of which a thread is. Exits and nets ask it where something is, and tell it what happens. */
abstract class Turn {
	/** Null if the calling thread is in no turn: at rest, in a call that leaves the area, and on all threads that do not run areas. */
	static @Nullable Turn get() {
		Here here = Here.get();
		if (here != null) return here.isAtRest() ? null : here;
		return CountedTurn.get();
	}

	/**
	 * Whether the place belongs to another area. Where nothing is loaded nobody can be disturbed, and on land that belongs to
	 * nobody yet no turn runs beside this one.
	 */
	abstract boolean isForeign(@Nullable Level where, int chunkX, int chunkZ);

	/** Whether the place is not on the land of this area. */
	abstract boolean isOutside(Level where, int chunkX, int chunkZ);

	abstract ServerLevel level();

	/** The level to which these scheduled ticks belong, null if it is another one. */
	@Nullable Level levelOf(LevelTicks<?> ticks) {
		return ticks == level().getBlockTicks() || ticks == level().getFluidTicks() ? level() : null;
	}

	/** Makes a call that the area must not make itself. The place is that of whoever it is about. */
	abstract <T> T leave(Crossing crossing, @Nullable Level where, int blockX, int blockZ, Supplier<T> call);

	/** The same for a call that is about the whole server. */
	abstract <T> T leave(Crossing crossing, Supplier<T> call);

	/** The turn is about to change something that belongs to another area. */
	abstract void trespass(Crossing crossing, @Nullable Level where, int blockX, int blockZ);
}
