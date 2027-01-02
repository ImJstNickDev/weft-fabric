/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crew;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.IntConsumer;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;

/**
 * Helper threads for work that is cut into parts.
 *
 * <p>The server thread takes parts like all the others and goes on when the last one is done. So for the rest of the
 * game no time has passed and nothing has happened at the same time. The parts of one job do run at the same time: they
 * may read the world, because nobody changes it meanwhile, but each may only write to what belongs to it. They must never
 * ask for a chunk with {@code Level.getChunk}, because that waits for the server thread, which waits here.
 */
public final class Crew {
	/** How many threads work at the same time, with the server thread. There are no others until the owner asks for them. */
	public static final int SIZE = Math.max(1, Integer.getInteger("weftfabric.threads", 1));
	/** A thread that has to wait looks this often before it lets the processor go. */
	private static final int LOOKS = 1000;
	private static final long NAP = 100_000; // nanoseconds
	/** Parts take less than a millisecond. One that takes this long waits for the server thread and would never end. */
	private static final long PATIENCE = 10_000_000_000L; // nanoseconds
	private static final Crew SERVER = new Crew(SIZE, PATIENCE, Thread::new);

	/** Works on the things from {@code from} up to {@code to}, which is not one of them. */
	public interface Part<T> {
		T work(int from, int to);
	}

	private final Thread[] helpers;
	private final long patience;
	private final ThreadFactory threads;
	/** How many threads there can be, with the server thread. */
	private int size;
	private volatile @Nullable Job job;

	Crew(int size, long patience, ThreadFactory threads) {
		this.size = size;
		this.patience = patience;
		this.threads = threads;
		helpers = new Thread[size - 1];
	}

	/**
	 * Calls the work once for each number from 0 to {@code parts - 1}, on any thread and in any order, and returns when all
	 * calls are over. If some of them fail, one of the exceptions is thrown here, and parts that nobody has begun are left out.
	 * If one never ends, this throws too and the server thread goes on without it.
	 * Only the server thread may use this. A part that has parts of its own does them alone.
	 */
	public static void run(int parts, IntConsumer work) {
		SERVER.share(parts, work);
	}

	/** Cuts so many things into parts and returns what the parts return, in the order of the things. */
	public static <T> List<T> collect(int things, int perPart, Part<T> work) {
		return SERVER.cut(things, perPart, work);
	}

	<T> List<T> cut(int things, int perPart, Part<T> work) {
		@SuppressWarnings("unchecked")
		T[] ret = (T[]) new Object[Math.ceilDiv(things, perPart)];
		share(ret.length, part -> ret[part] = work.work(part * perPart, Math.min(things, (part + 1) * perPart)));
		return Arrays.asList(ret);
	}

	void share(int parts, IntConsumer work) {
		Job mine = new Job(parts, work, Thread.currentThread());
		boolean shared = parts > 1 && job == null;

		try {
			if (shared) {
				job = mine;
				wake(Math.min(parts, size) - 1);
			}

			mine.takeParts();
			if (!mine.await(patience)) mine.problem = stuck();
		} finally {
			if (shared) job = null;
		}

		if (mine.problem != null) Crew.<RuntimeException>rethrow(mine.problem);
	}

	private void wake(int number) {
		for (int i = 0; i < number; i++) {
			if (helpers[i] != null && helpers[i].isAlive()) {
				LockSupport.unpark(helpers[i]);
				continue;
			}

			helpers[i] = threads.newThread(this::help);
			helpers[i].setName("weft-fabric helper " + (i + 1));
			helpers[i].setDaemon(true);

			try {
				helpers[i].start();
			} catch (OutOfMemoryError e) {
				size = i + 1;
				LogUtils.getLogger().warn("[weft-fabric] the system allows no more threads, so only {} work together", size, e);
				return;
			}
		}
	}

	private void help() {
		while (true) {
			if (takeParts()) continue;

			LockSupport.park(this);
			Thread.interrupted(); // or it could never sleep again
		}
	}

	/** Returns false if there was nothing to do. A sleeping helper is not in here, so it does not keep the last job in memory. */
	private boolean takeParts() {
		Job next = job;
		return next != null && next.takeParts();
	}

	/** What the log needs: where the helpers are at this moment. */
	private IllegalStateException stuck() {
		IllegalStateException ret = new IllegalStateException("A helper thread does not come back");

		for (Thread helper : helpers) {
			if (helper == null) continue;

			Exception place = new Exception(helper.getName());
			place.setStackTrace(helper.getStackTrace());
			ret.addSuppressed(place);
		}

		return ret;
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> void rethrow(Throwable problem) throws T {
		throw (T) problem;
	}

	private static final class Job {
		private final int parts;
		private final IntConsumer work;
		private final Thread owner;
		private final AtomicInteger taken = new AtomicInteger();
		private final AtomicInteger done = new AtomicInteger();
		/** Parts that begin after it are left out. */
		private volatile @Nullable Throwable problem;

		private Job(int parts, IntConsumer work, Thread owner) {
			this.parts = parts;
			this.work = work;
			this.owner = owner;
		}

		/** Returns false if none was left. */
		private boolean takeParts() {
			int part = taken.getAndIncrement();
			if (part >= parts) return false;

			for (; part < parts; part = taken.getAndIncrement()) {
				try {
					if (problem == null) work.accept(part);
				} catch (Throwable e) {
					problem = e;
				} finally {
					if (done.incrementAndGet() == parts) LockSupport.unpark(owner);
				}
			}

			return true;
		}

		/** Returns false if a part does not end. Only parts that a helper has begun can still be open here. */
		private boolean await(long patience) {
			for (int looks = 0; looks < LOOKS; looks++) {
				if (done.get() == parts) return true;
				Thread.onSpinWait();
			}

			long start = System.nanoTime();

			for (long naps = 0; done.get() < parts; naps++) {
				// the clock is not enough, because it goes on when the whole JVM stands still. Naps are not enough, because an interrupt makes them short
				if (naps * NAP > patience / 10 && System.nanoTime() - start > patience) return false;
				LockSupport.parkNanos(this, NAP);
			}

			return true;
		}
	}
}
