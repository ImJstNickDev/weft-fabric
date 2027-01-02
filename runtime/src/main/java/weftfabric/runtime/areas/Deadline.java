/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Waits for the end of a tick in which something went wrong, and for the end of the program if it has to stop. Both may never
 * come: somebody holds a lock that the server thread needs, or a damaged table sends whoever reads it in a circle. Vanilla's
 * watchdog looks for that only until the server stops, and many servers run without it.
 *
 * <p>For the same reasons a round may never end although nobody has noticed a fault. That is one.
 */
final class Deadline implements Runnable {
	private final Duration mostForTick, mostForStop;
	private final Consumer<String> breakOff;
	private final Runnable reportRound;
	private final CountDownLatch fault = new CountDownLatch(1), tickEnd = new CountDownLatch(1);

	/** When the round began that is going on, 0 if there is none. */
	private volatile long roundStart;

	/**
	 * @param breakOff what to do if nothing goes on any more
	 * @param reportRound notes a fault, because a round takes longer than a whole tick may
	 */
	Deadline(Duration mostForTick, Duration mostForStop, Consumer<String> breakOff, Runnable reportRound) {
		this.mostForTick = mostForTick;
		this.mostForStop = mostForStop;
		this.breakOff = breakOff;
		this.reportRound = reportRound;
	}

	/** Any thread: from now on the time counts. */
	void start() {
		fault.countDown();
	}

	void startRound() {
		roundStart = System.nanoTime() | 1;
	}

	void endRound() {
		roundStart = 0;
	}

	void endTick() {
		tickEnd.countDown();
	}

	@Override
	public void run() {
		try {
			while (!fault.await(mostForTick.toMillis() / 10, TimeUnit.MILLISECONDS)) {
				long start = roundStart;
				if (start != 0 && System.nanoTime() - start > mostForTick.toNanos()) reportRound.run();
			}

			if (!tickEnd.await(mostForTick.toMillis(), TimeUnit.MILLISECONDS)) {
				breakOff.accept("The tick with the fault did not end within " + mostForTick.toSeconds() + " seconds.");
			} else if (Guard.mayBeDamaged()) {
				Thread.sleep(mostForStop);
				breakOff.accept("The server did not stop within " + mostForStop.toSeconds() + " seconds.");
			}
		} catch (InterruptedException e) {
			// nobody does that, and without this thread the server only waits longer
		}
	}
}
