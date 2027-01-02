/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.SplittableRandom;
import java.util.random.RandomGenerator;

import weftfabric.testkit.agent.Stall;

/**
 * Puts the engine for areas under pressure, so that its mistakes come out: another order of the areas with every seed, and
 * threads that sleep in bad moments. None of it may make a difference for the game. See also {@link LateCalls}.
 */
public final class Pressure {
	private static final boolean STALL = Scenario.CURRENT != null && Scenario.CURRENT.stall;

	private Pressure() {
	}

	/** Who decides in which order the areas have their turns in the form "shuffled". The one of the engine knows nothing of our seed. */
	public static RandomGenerator order() {
		return new SplittableRandom(Scenario.CURRENT.seed);
	}

	/** To be called by an area thread before it does anything. */
	static void join() {
		if (STALL) Stall.join(Scenario.CURRENT.seed);
	}

	/** A moment in which a sleep could show a mistake. */
	public static void stall() {
		if (STALL) Stall.atBorder();
	}
}
