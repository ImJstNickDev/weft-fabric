/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

import org.jetbrains.annotations.Nullable;

/**
 * Counts the tasks of Minecraft's thread pools from the moment somebody hands them over until they are done. The pools
 * themselves count a thread only after it has woken up, which can take a while on a busy machine.
 *
 * <p>If chunks come and go during a run, that is not enough: which of them is there first depends on the speed of the
 * threads. Then the tasks take turns. They wait in one queue until the server thread has nothing else to do, and only one
 * of them works at a time.
 */
public final class CountedPool extends AbstractExecutorService {
	private static final int MAX_DELAY = 500_000;
	private static final AtomicInteger OPEN = new AtomicInteger();
	/** Areas hand over tasks side by side. They come in the order of the areas and not of the clock, and inside of an area as they were given. */
	private static final Queue<Task> WAITING = new PriorityBlockingQueue<>(64, Comparator.<Task>comparingLong(task -> task.stage).thenComparingInt(task -> task.area).thenComparingLong(task -> task.number));
	private static final AtomicLong TASKS = new AtomicLong();
	/** A task that takes longer and only waits itself needs another one to get on. */
	private static final long STUCK = TimeUnit.MILLISECONDS.toNanos(20);
	private static final long SPIN = TimeUnit.MICROSECONDS.toNanos(20);
	private static volatile boolean inTurns;
	private final ExecutorService pool;

	public CountedPool(ExecutorService pool) {
		this.pool = pool;
	}

	static boolean isAnyBusy() {
		return OPEN.get() > 0;
	}

	static boolean isInTurns() {
		return inTurns;
	}

	static void takeTurns(boolean on) {
		inTurns = on;

		if (!on) {
			release();
		}
	}

	private static void release() {
		for (Task task = WAITING.poll(); task != null; task = WAITING.poll()) {
			task.pool.execute(task);
		}
	}

	static boolean isAnyWaiting() {
		return !WAITING.isEmpty();
	}

	/** Lets the next task work and returns when it is done. Without a task it returns false. */
	static synchronized boolean runNext() {
		Task task = WAITING.poll();

		if (task == null) {
			return false;
		}

		task.boss = Thread.currentThread();
		task.pool.execute(task);

		for (long start = System.nanoTime(); !task.done;) {
			long waited = System.nanoTime() - start;

			if (waited < SPIN) {
				Thread.onSpinWait();
			} else {
				LockSupport.parkNanos(SPIN);
			}

			if (waited > STUCK && task.isStuck()) {
				break;
			}
		}

		return true;
	}

	@Override
	public void execute(Runnable work) {
		OPEN.incrementAndGet();
		Task task = new Task(pool, work);

		if (inTurns) {
			WAITING.add(task);

			if (!inTurns) {
				release();
			}
		} else {
			pool.execute(task);
		}
	}

	@Override
	public void shutdown() {
		pool.shutdown();
	}

	@Override
	public List<Runnable> shutdownNow() {
		return pool.shutdownNow();
	}

	@Override
	public boolean isShutdown() {
		return pool.isShutdown();
	}

	@Override
	public boolean isTerminated() {
		return pool.isTerminated();
	}

	@Override
	public boolean awaitTermination(long time, TimeUnit unit) throws InterruptedException {
		return pool.awaitTermination(time, unit);
	}

	private static final class Task implements Runnable {
		final ExecutorService pool;
		private final Runnable work;
		private final long stage = Engine.stage(), number = TASKS.incrementAndGet();
		private final int area = Engine.isInTurn() ? Engine.area() : Engine.NOBODY;
		@Nullable
		volatile Thread boss;
		@Nullable
		private volatile Thread worker;
		volatile boolean done;

		Task(ExecutorService pool, Runnable work) {
			this.pool = pool;
			this.work = work;
		}

		@Override
		public void run() {
			worker = Thread.currentThread();

			try {
				if (Scenario.CURRENT.slowPools) {
					LockSupport.parkNanos(System.nanoTime() % MAX_DELAY);
				}

				work.run();
			} finally {
				OPEN.decrementAndGet();
				worker = null;
				done = true;
				LockSupport.unpark(boss);
			}
		}

		boolean isStuck() {
			Thread thread = worker;
			return thread != null && (thread.getState() == Thread.State.WAITING || thread.getState() == Thread.State.BLOCKED);
		}
	}
}
