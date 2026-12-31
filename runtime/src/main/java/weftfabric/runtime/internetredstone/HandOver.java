/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.internetredstone;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;

/**
 * A web request whose work is done by the server thread, while the network stays with the thread of the web server.
 *
 * <p>The same code changes a block and writes the answer. So {@link #answer} only keeps an answer that the server thread
 * gives, and the thread of the web server sends it.
 */
final class HandOver {
	/** What the current thread works on, if it is the server thread. */
	private static final ThreadLocal<HandOver> CURRENT = new ThreadLocal<>();

	private final Runnable work;
	private final AtomicBoolean taken = new AtomicBoolean();
	private final CountDownLatch done = new CountDownLatch(1);
	private final List<Runnable> answers = new ArrayList<>();
	private Throwable problem;

	private HandOver(Runnable work) {
		this.work = work;
	}

	/**
	 * Lets the server thread do the work and then sends the answer.
	 *
	 * @param server runs a task on the server thread, sooner or later
	 * @param isStopped whether the server has stopped, so that it will not run anything any more
	 * @return false if the server thread did not start in time. Then it will not do the work later either.
	 * @throws Throwable what the work has thrown
	 */
	static boolean run(Executor server, BooleanSupplier isStopped, long limitNanos, Runnable work) throws Throwable {
		HandOver request = new HandOver(work);
		server.execute(request::work);
		long start = System.nanoTime();

		while (!request.done.await(50, TimeUnit.MILLISECONDS)) {
			boolean givesUp = isStopped.getAsBoolean() || System.nanoTime() - start > limitNanos;
			// Once the server thread has started, the block may be changed already, so only the real answer will do.
			if (givesUp && request.taken.compareAndSet(false, true)) return false;
		}

		request.answers.forEach(Runnable::run);
		if (request.problem != null) throw request.problem;
		return true;
	}

	/** Sends an answer: at once, or after the work if this is the server thread. */
	static void answer(Runnable answer) {
		HandOver request = CURRENT.get();

		if (request == null) {
			answer.run();
		} else {
			request.answers.add(answer);
		}
	}

	private void work() {
		if (!taken.compareAndSet(false, true)) return;

		CURRENT.set(this);

		try {
			work.run();
		} catch (Throwable e) {
			problem = e;
		} finally {
			CURRENT.remove();
			done.countDown();
		}
	}
}
