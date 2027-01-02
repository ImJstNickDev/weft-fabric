/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.concurrent.locks.LockSupport;

/**
 * Lets area threads sleep now and then for up to a millisecond, always where two of them could disturb each other: at the
 * borders of turns, at exits and before locks. What otherwise happens once in a week then happens in every run.
 */
public final class Stall {
	/** One in so many moments becomes a sleep. */
	private static final int AT_BORDERS = 64, BEFORE_LOCKS = 256;
	private static final int LONGEST = 1_000_000; // nanoseconds

	/** The area threads. Only replaced as a whole. */
	private static volatile Thread[] threads = {};
	/** Has a seed of its own, because the numbers of the game must not change. */
	private static final ThreadLocal<SplittableRandom> LUCK = new ThreadLocal<>();

	private Stall() {
	}

	/** From now on this thread sleeps in between. It may say so again and again. Another seed means other sleeps. */
	public static void join(long seed) {
		if (isIn()) return;
		LUCK.set(new SplittableRandom(seed * Short.MAX_VALUE + Thread.currentThread().threadId()));

		synchronized (Stall.class) {
			Thread[] more = Arrays.copyOf(threads, threads.length + 1);
			more[threads.length] = Thread.currentThread();
			threads = more;
		}
	}

	private static boolean isIn() {
		Thread self = Thread.currentThread();

		for (Thread thread : threads) {
			if (thread == self) return true;
		}

		return false;
	}

	/** Between two turns, and before and after a late call. */
	public static void atBorder() {
		if (isIn()) pause(AT_BORDERS);
	}

	/** Every lock of the game and of the mods calls this, on all threads. */
	public static void beforeLock() {
		if (threads.length != 0 && isIn()) pause(BEFORE_LOCKS);
	}

	private static void pause(int rare) {
		SplittableRandom luck = LUCK.get();
		if (luck.nextInt(rare) == 0) LockSupport.parkNanos(Stall.class, luck.nextInt(LONGEST));
	}
}
