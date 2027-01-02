/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import java.util.Arrays;

/** Where the players of a level were at the start of the loop over all entities. Only x and z: height does not count. */
final class Places {
	private final double rangeSquared;
	private double[] all = new double[16];
	private int length;

	Places(double range) {
		rangeSquared = range * range;
	}

	void clear() {
		length = 0;
	}

	void add(double x, double z) {
		if (length == all.length) all = Arrays.copyOf(all, 2 * length);

		all[length++] = x;
		all[length++] = z;
	}

	/** Whether nobody is in range of this place. */
	boolean isFar(double x, double z) {
		for (int i = 0; i < length; i += 2) {
			double dx = all[i] - x;
			double dz = all[i + 1] - z;
			if (dx * dx + dz * dz <= rangeSquared) return false;
		}

		return true;
	}
}
