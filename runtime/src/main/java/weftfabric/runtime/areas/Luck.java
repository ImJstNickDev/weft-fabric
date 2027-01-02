/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/**
 * Where the random numbers of a turn come from while areas run side by side. Every turn starts with a seed of its own, so what
 * it gets does not depend on who had a turn before, on how many threads there are, or on where the land was cut.
 */
public final class Luck {
	private Luck() { }

	/** @param draw one random number of the level for each loop
	 * @param number the number of the entity, or the place of the chunk */
	static long seedOf(long draw, long number) {
		return mix(draw + number * 0x9E3779B97F4A7C15L);
	}

	/** Variant 13 of Stafford, as in {@code RandomSupport.mixStafford13}. */
	private static long mix(long seed) {
		seed = (seed ^ seed >>> 30) * 0xBF58476D1CE4E5B9L;
		seed = (seed ^ seed >>> 27) * 0x94D049BB133111EBL;
		return seed ^ seed >>> 31;
	}
}
