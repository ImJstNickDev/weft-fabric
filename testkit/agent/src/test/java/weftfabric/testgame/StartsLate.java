/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testgame;

import java.util.Random;

/** Like a class of a mod that takes a random number when somebody needs it for the first time. */
public final class StartsLate {
	private static final Random RANDOM = new Random();

	private StartsLate() {
	}

	public static int roll() {
		return RANDOM.nextInt(6);
	}
}
