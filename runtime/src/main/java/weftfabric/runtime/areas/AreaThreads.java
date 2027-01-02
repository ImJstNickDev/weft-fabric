/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.LockSupport;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;

/**
 * The threads on which areas run. The server thread does not take part: it waits for them and does their late calls.
 *
 * <p>Waking a thread can take 0.2 ms, and a fork has many short rounds. So they sleep only between two forks.
 */
final class AreaThreads {
	private final List<AreaThread> threads = new ArrayList<>();
	private volatile boolean isAwake;
	private volatile @Nullable Round round;

	/** Returns how many there are now, because the system may not allow as many as we want. */
	int wake(int wanted) {
		isAwake = true;
		for (int i = 0; i < Math.min(wanted, threads.size()); i++) LockSupport.unpark(threads.get(i));
		while (threads.size() < wanted && start()) { }

		return Math.min(wanted, threads.size());
	}

	private boolean start() {
		int number = threads.size();
		AreaThread thread = new AreaThread(() -> live(number));
		thread.setName("weft-fabric area thread " + (number + 1));
		thread.setDaemon(true);
		thread.setUncaughtExceptionHandler(AreaThreads::reportDeath);

		try {
			thread.start();
		} catch (OutOfMemoryError e) {
			LogUtils.getLogger().warn("[weft-fabric] the system allows no more threads, so areas run on {}", number, e);
			return false;
		}

		threads.add(thread);
		return true;
	}

	/** Nothing of a turn can end one of them, so this is a mistake of ours. The server thread may wait for it until {@link Deadline} ends that. */
	private static void reportDeath(Thread thread, Throwable e) {
		Guard.report(Crossing.Kind.FAULT_B, () -> thread.getName() + " has died", e);
		thread.getThreadGroup().uncaughtException(thread, e); // what happens without us
	}

	/** Returns when the round is over. */
	void run(Round next) {
		round = next;
		next.serve();
	}

	void sleep() {
		round = null;
		isAwake = false;
	}

	private void live(int number) {
		Round last = null;

		while (true) {
			Round next = round;

			if (next != null && next != last && number < next.threads()) {
				next.work(number);
				last = next;
			} else if (isAwake) {
				Thread.onSpinWait();
			} else {
				last = null; // it keeps a whole level in memory
				LockSupport.park(this);
				Thread.interrupted(); // or it could never sleep again
			}
		}
	}
}
