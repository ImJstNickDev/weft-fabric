/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import org.jetbrains.annotations.Nullable;

/**
 * Areas run side by side until each one has come to its end. Whoever comes to a turn that has to be alone makes room for
 * another area. When a thread finds no other one, all stand for a moment and the server thread does the turns of this kind.
 *
 * <p>A turn never waits for anybody, with one exception, the late call: the turn stands where it is, all others stand before
 * their next turn, and the server thread does the call while nothing else runs. Two marks make sure of that. A thread first
 * writes that it is in a turn and then looks whether all have to stand. The server thread waits until nobody is in a turn
 * after all have been told to stand. So at least one of the two sees the other.
 *
 * <p>A turn that looks at other areas, or that nobody has expected to make such a call, says so in the call. Then it goes on while
 * the others stand, and the round is over when it has come to its end.
 *
 * <p>This class knows nothing about the game.
 */
final class Round {
	/** What one area has to do. All of it happens on one thread, apart from late calls. */
	interface Part {
		/** The thread that calls this does the next turns. May come while all stand, so it only tells the thread whom it works for. */
		default void enter() { }

		default void leave() { }

		/** Does the next turn. Returns false if none is left or if the next one has to be alone; then nothing has happened. */
		boolean turn();

		/** After {@link #turn} has said no: whether there is a next one. */
		default boolean isBlocked() {
			return false;
		}

		/** Whatever has to have an order between areas uses this number. */
		int order();
	}

	/** What the server thread does when all stand. */
	interface Rest {
		/** From here on the tables of the level may be changed. */
		void begin();

		/**
		 * Between the other two, if nobody is in the middle of a turn: does the turns that have to be alone, until each of these
		 * parts can go on beside others. Returns false if the round has to end.
		 */
		default boolean doAloneTurns(List<Part> blocked) {
			throw new UnsupportedOperationException();
		}

		/** They are frozen again. Returns false if the areas must not go on side by side. */
		boolean end();
	}

	private static final int STANDS = 0, IN_TURN = 1, WAITS = 2;
	/** A thread that has to wait looks this often before it lets the processor go. */
	private static final int LOOKS = 1000;
	private static final long NAP = 100_000; // nanoseconds

	private final Part[] parts;
	private final Rest rest;
	private final Worker[] workers;
	private final Thread server = Thread.currentThread();
	private final AtomicInteger taken = new AtomicInteger();
	private final AtomicInteger done = new AtomicInteger();
	/** Their next turn has to be alone. */
	private final Queue<Part> blocked = new ConcurrentLinkedQueue<>();
	/** They were blocked and can go on. */
	private final Queue<Part> freed = new ConcurrentLinkedQueue<>();
	/** All have to stand before their next turn. */
	private volatile boolean stop;
	/** Nobody may begin another turn. Only the server thread writes it, and only while all stand. */
	private volatile boolean over;
	private volatile boolean failed;
	/** A turn in the middle has to stay alone. Only the server thread uses it. */
	private boolean endsHere;
	/** What the server thread itself could not do. */
	private @Nullable Throwable problem;

	/** Only the server thread makes rounds. The parts are taken in the given order, so the longest should be the first one. */
	Round(Part[] parts, int threads, Rest rest) {
		this.parts = parts;
		this.rest = rest;
		workers = new Worker[threads];
		Arrays.setAll(workers, i -> new Worker());
	}

	/** How many have to call {@link #work}, each with its own number below this one. */
	int threads() {
		return workers.length;
	}

	/** Everything on the server thread, one part after the other. */
	void runHere() {
		for (Part part : parts) {
			part.enter();

			try {
				while (!over && part.turn()) { }
			} finally {
				part.leave();
			}
		}
	}

	/** The same in an order of no meaning: any part goes on for a few turns, then another one. Shows who relies on an order. */
	void runHere(RandomGenerator luck, int mostTurns) {
		List<Part> open = new ArrayList<>(Arrays.asList(parts));

		while (!over && !open.isEmpty()) {
			Part part = open.get(luck.nextInt(open.size()));
			part.enter();

			try {
				for (int turns = luck.nextInt(mostTurns); turns >= 0 && !over; turns--) {
					if (!part.turn()) {
						open.remove(part);
						break;
					}
				}
			} finally {
				part.leave();
			}
		}
	}

	/** What each of the threads does, with a number of its own. */
	void work(int number) {
		Worker me = workers[number];
		AreaThread thread = AreaThread.current();
		me.thread = thread;
		thread.worker = me;

		for (Part next = waitForPart(); next != null; next = waitForPart()) {
			me.part = next;
			run(me);

			if (next.isBlocked() && !over) {
				blocked.add(next);
			} else {
				done.incrementAndGet();
				LockSupport.unpark(server);
			}
		}

		thread.worker = null;
	}

	/** Returns null at the end of the round. It never lets the processor go, because there is more to do in a moment. */
	private @Nullable Part waitForPart() {
		while (!over && done.get() < parts.length) {
			Part part = takePart();
			if (part != null) return part;

			if (!stop && !blocked.isEmpty()) {
				stop = true;
				LockSupport.unpark(server);
			}

			Thread.onSpinWait();
		}

		return null;
	}

	private @Nullable Part takePart() {
		int next = taken.get() < parts.length ? taken.getAndIncrement() : parts.length;
		return next < parts.length ? parts[next] : freed.poll();
	}

	private void run(Worker me) {
		me.state = IN_TURN;

		try {
			me.part.enter();

			while (!stop || stand(me)) {
				if (!me.part.turn()) break;
			}
		} catch (Throwable e) {
			me.fail(e);
			failed = true;
			stop = true;
		} finally {
			me.part.leave();
			me.state = STANDS;
		}
	}

	/** Returns false if the round is over. */
	private boolean stand(Worker me) {
		do {
			me.state = STANDS;
			LockSupport.unpark(server);
			for (int looks = 0; stop && !over; looks++) pause(looks);
			if (over) return false;
			me.state = IN_TURN;
		} while (stop);

		return true;
	}

	/**
	 * A late call: while nothing else runs, the server thread does this in the name of the turn that asks. Only from inside of a
	 * turn, and only without a lock.
	 */
	<T> T call(Supplier<T> work) {
		return Thread.currentThread() == server ? callHere(work) : ask(AreaThread.current().worker, work);
	}

	/** In a late call: nobody begins another turn. Those in the middle are brought to their ends one after the other. */
	void endHere() {
		endsHere = true;
	}

	/**
	 * Lets everybody stand before his next turn, and the server thread look whether the areas may go on. Anybody in a turn may
	 * say so at any moment. It does not wait, and the turn goes on to its end.
	 */
	void standStill() {
		if (Thread.currentThread() == server) {
			callHere(() -> null);
		} else {
			stop = true;
			LockSupport.unpark(server);
		}
	}

	private <T> T callHere(Supplier<T> work) {
		rest.begin();

		try {
			return work.get();
		} finally {
			if (!rest.end() || endsHere) over = true;
		}
	}

	private <T> T ask(Worker me, Supplier<T> work) {
		Request<T> request = new Request<>(work);
		me.request = request;
		stop = true;
		me.state = WAITS;
		LockSupport.unpark(server);
		for (int looks = 0; !request.isAnswered; looks++) pause(looks);
		if (request.problem != null) Round.<RuntimeException>rethrow(request.problem);
		return request.answer;
	}

	/** What the server thread does meanwhile. Returns when all parts are over, and throws what the first of them has thrown. */
	void serve() {
		for (int looks = 0; done.get() < parts.length; looks++) {
			if (over) {
				while (takePart() != null || blocked.poll() != null) done.incrementAndGet(); // nobody else takes them now
				pause(looks);
			} else if (stop) {
				answer();
				looks = 0;
			} else {
				pause(looks);
			}
		}

		Throwable first = problem;
		int order = Integer.MAX_VALUE;

		for (Worker worker : workers) {
			if (worker.problem != null && worker.problemOrder < order) {
				first = worker.problem;
				order = worker.problemOrder;
			}
		}

		if (first != null) Round.<RuntimeException>rethrow(first);
	}

	/**
	 * Waits until all stand, does the calls in the order of the areas, and lets everybody go on. Without calls nobody is in the
	 * middle of a turn, so it is the moment for turns that have to be alone.
	 */
	private void answer() {
		List<Worker> waiting = new ArrayList<>();

		for (Worker worker : workers) {
			for (int looks = 0; worker.state == IN_TURN; looks++) pause(looks);
			if (worker.state == WAITS) waiting.add(worker);
		}

		waiting.sort(Comparator.comparingInt(worker -> worker.part.order()));
		List<Part> alone = new ArrayList<>();

		if (waiting.isEmpty() && !failed) {
			for (Part part = blocked.poll(); part != null; part = blocked.poll()) alone.add(part);
			alone.sort(Comparator.comparingInt(Part::order));
		}

		boolean goesOn = callFor(waiting, alone) && !failed;
		freed.addAll(alone);

		if (goesOn) {
			stop = false; // before anybody goes on, because he may ask again at once
			wakeStanding();
			for (Worker worker : waiting) goOn(worker);
		} else {
			over = true;
			wakeStanding();

			for (Worker worker : waiting) {
				goOn(worker);
				letFinish(worker);
			}
		}
	}

	private boolean callFor(List<Worker> waiting, List<Part> alone) {
		try {
			rest.begin();
			for (Worker worker : waiting) worker.request.run();
			boolean mayGoOn = alone.isEmpty() || rest.doAloneTurns(alone);
			return rest.end() && mayGoOn && !endsHere;
		} catch (Throwable e) {
			// The calls themselves keep their exceptions, so this one is ours. Nobody may be left waiting for an answer.
			if (problem == null) problem = e;
			for (Worker worker : waiting) worker.request.fail(e);
			return false;
		}
	}

	private static void goOn(Worker worker) {
		Request<?> request = worker.request;
		worker.request = null;
		worker.state = IN_TURN;
		request.isAnswered = true;
		LockSupport.unpark(worker.thread);
	}

	/** The round is over, and all others stand: the turns that wait are brought to their ends one after the other. */
	private void letFinish(Worker worker) {
		for (int looks = 0; worker.state != STANDS; looks++) {
			if (worker.state == WAITS) {
				callFor(List.of(worker), List.of());
				goOn(worker);
				looks = 0;
			} else {
				pause(looks);
			}
		}
	}

	private void wakeStanding() {
		for (Worker worker : workers) {
			if (worker.state == STANDS && worker.thread != null) LockSupport.unpark(worker.thread);
		}
	}

	/** Whether the areas did not go on side by side although turns may be left. */
	boolean isOver() {
		return over;
	}

	private void pause(int looks) {
		if (looks < LOOKS) {
			Thread.onSpinWait();
		} else {
			LockSupport.parkNanos(this, NAP);
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> void rethrow(Throwable problem) throws T {
		throw (T) problem;
	}

	/** One thread in this round. */
	static final class Worker {
		private volatile int state = STANDS;
		private volatile @Nullable AreaThread thread;
		// the others read these only after the state
		private @Nullable Part part;
		private @Nullable Request<?> request;
		private @Nullable Throwable problem;
		private int problemOrder;

		private void fail(Throwable e) {
			if (problem == null) {
				problem = e;
				problemOrder = part.order();
			}
		}
	}

	private static final class Request<T> {
		private final Supplier<T> work;
		private @Nullable T answer;
		private @Nullable Throwable problem;
		private boolean isDone;
		/** Written last. */
		private volatile boolean isAnswered;

		private Request(Supplier<T> work) {
			this.work = work;
		}

		private void run() {
			try {
				answer = work.get();
			} catch (Throwable e) {
				problem = e;
			} finally {
				isDone = true;
			}
		}

		/** Only if it has not been done. */
		private void fail(Throwable e) {
			if (!isDone) problem = e;
		}
	}
}
