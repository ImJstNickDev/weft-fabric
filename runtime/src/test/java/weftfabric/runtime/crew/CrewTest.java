/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.crew;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Each test has a thread of its own, which stands for the server thread. Only so a test that hangs comes to an end. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class CrewTest {
	private static final long SECOND = 1_000_000_000L;

	private final List<Thread> helpers = new CopyOnWriteArrayList<>();

	private Crew crew(int size) {
		return crew(size, 30 * SECOND);
	}

	private Crew crew(int size, long patience) {
		return new Crew(size, patience, work -> {
			Thread ret = new Thread(work);
			helpers.add(ret);
			return ret;
		});
	}

	private static void waitUntil(BooleanSupplier condition, String what) {
		long end = System.nanoTime() + 10 * SECOND;

		while (!condition.getAsBoolean()) {
			assertTrue(System.nanoTime() < end, what);
			LockSupport.parkNanos(SECOND / 1000);
		}
	}

	/** Gives every thread a part and lets none of them go before all are there. */
	private static Set<Thread> everybody(Crew crew, int size) {
		Set<Thread> ret = ConcurrentHashMap.newKeySet();
		crew.share(size, part -> {
			ret.add(Thread.currentThread());
			waitUntil(() -> ret.size() == size, "not all threads take part");
		});
		return ret;
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 3, 4, 16})
	void takesEachPartOnce(int size) {
		Crew crew = crew(size);

		for (int parts : new int[] {0, 1, 2, 3, 7, 15, 16, 17, 64, 1000}) {
			for (int round = 0; round < 200; round++) {
				AtomicIntegerArray calls = new AtomicIntegerArray(parts);
				crew.share(parts, calls::incrementAndGet);
				for (int i = 0; i < parts; i++) assertEquals(1, calls.get(i), "part " + i + " of " + parts);
			}
		}

		assertEquals(size - 1, helpers.size());
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 4, 16})
	void sharesTheWork(int size) {
		Set<Thread> threads = everybody(crew(size), size);
		assertTrue(threads.contains(Thread.currentThread()));
		assertTrue(helpers.stream().allMatch(Thread::isDaemon), "or the server could not stop");
	}

	/** With delays at the places where a thread can come too late for a job, or still be in the last one. */
	@ParameterizedTest
	@ValueSource(ints = {1, 2, 4, 16})
	void seesWhatThePartsHaveWritten(int size) {
		Crew crew = crew(size);
		Random random = new Random(size);

		for (int round = 0; round < 5000; round++) {
			int[] results = new int[random.nextInt(40)], expected = new int[results.length], delays = new int[results.length];

			for (int i = 0; i < results.length; i++) {
				expected[i] = random.nextInt();
				delays[i] = random.nextInt(4) == 0 ? random.nextInt(2000) : 0;
			}

			crew.share(results.length, part -> {
				LockSupport.parkNanos(delays[part] > 1990 ? 100_000 : 0);
				for (int i = 0; i < delays[part]; i++) Thread.onSpinWait();
				results[part] += expected[part];
			});
			assertArrayEquals(expected, results);
			for (int i = 0; i < delays.length / 20; i++) Thread.onSpinWait();
		}
	}

	@ParameterizedTest
	@ValueSource(ints = {1, 2, 4, 16})
	void cutsThingsIntoParts(int size) {
		Crew crew = crew(size);

		for (int things : new int[] {0, 1, 47, 48, 49, 95, 96, 97, 5000}) {
			List<List<Integer>> parts = crew.cut(things, 48, (from, to) -> IntStream.range(from, to).boxed().toList());
			assertEquals(IntStream.range(0, things).boxed().toList(), parts.stream().flatMap(List::stream).toList(), "every thing once and in order");
			assertEquals((things + 47) / 48, parts.size());
			assertTrue(parts.stream().allMatch(part -> !part.isEmpty() && part.size() <= 48));
		}
	}

	@Test
	void throwsWhatAPartThrows() {
		Crew crew = crew(4);

		for (Throwable problem : List.of(new IllegalStateException("on purpose"), new NoSuchMethodError("on purpose"), new StackOverflowError("on purpose"))) {
			for (int bad = 0; bad < 40; bad++) {
				int number = bad;
				assertSame(problem, assertThrows(Throwable.class, () -> crew.share(40, part -> {
					if (part == number) CrewTest.<RuntimeException>fail(problem);
				})));
			}
		}

		AtomicInteger calls = new AtomicInteger();
		crew.share(40, part -> calls.incrementAndGet());
		assertEquals(40, calls.get(), "the crew works on after a problem");
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> void fail(Throwable problem) throws T {
		throw (T) problem;
	}

	@Test
	void letsAPartHavePartsOfItsOwn() {
		Crew crew = crew(4);
		AtomicInteger calls = new AtomicInteger();

		for (int round = 0; round < 200; round++) {
			crew.share(5, part -> crew.share(7, inner -> calls.incrementAndGet()));
			assertEquals((round + 1) * 35, calls.get());
		}
	}

	/** Like a part that asks for a chunk: it waits for the server thread, which waits for the part. */
	@Test
	void goesOnWithoutAPartThatNeverEnds() {
		Crew crew = crew(4, SECOND / 10);
		CountDownLatch chunk = new CountDownLatch(1);
		AtomicInteger waiting = new AtomicInteger(), late = new AtomicInteger();
		Thread server = Thread.currentThread();

		IllegalStateException problem = assertThrows(IllegalStateException.class, () -> crew.share(100, part -> {
			if (Thread.currentThread() == server) {
				waitUntil(() -> waiting.get() > 0, "no helper came");
			} else if (waiting.incrementAndGet() == 1) {
				askForAChunk(chunk);
				late.incrementAndGet();
			}
		}));

		assertTrue(List.of(problem.getSuppressed()).stream().flatMap(place -> List.of(place.getStackTrace()).stream()).anyMatch(line -> line.getMethodName().equals("askForAChunk")),
				"the log has to say where it hangs");

		for (int round = 0; round < 100; round++) {
			AtomicInteger calls = new AtomicInteger();
			crew.share(100, part -> calls.incrementAndGet());
			assertEquals(100, calls.get(), "the others work on");
		}

		assertEquals(0, late.get());
		chunk.countDown();
		waitUntil(() -> late.get() == 1, "the helper is still there");
		assertEquals(4, everybody(crew, 4).size(), "and it works again");
	}

	private static void askForAChunk(CountDownLatch chunk) {
		try {
			chunk.await();
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}
	}

	/** A container can have a limit. Each try costs time and a line on the console, so there is only one. */
	@Test
	void worksWithTheThreadsThatItGets() {
		AtomicInteger tries = new AtomicInteger();
		Crew crew = new Crew(4, 30 * SECOND, work -> new Thread(work) {
			@Override
			public void start() {
				if (tries.incrementAndGet() == 2) throw new OutOfMemoryError("on purpose");
				super.start();
			}
		});

		for (int round = 0; round < 100; round++) {
			AtomicInteger calls = new AtomicInteger();
			crew.share(100, part -> calls.incrementAndGet());
			assertEquals(100, calls.get());
		}

		assertEquals(2, tries.get());
		assertEquals(2, everybody(crew, 2).size());
	}

	@Test
	void forgetsTheLastJob() {
		Crew crew = crew(4);
		WeakReference<Object> sections = new WeakReference<>(useAnObject(crew));
		waitUntil(() -> {
			System.gc();
			return sections.get() == null;
		}, "an idle helper still knows its last job");
		assertEquals(4, everybody(crew, 4).size());
	}

	private static Object useAnObject(Crew crew) {
		Object ret = new Object();
		Set<Thread> threads = ConcurrentHashMap.newKeySet();
		crew.share(4, part -> {
			assertEquals(ret, ret);
			threads.add(Thread.currentThread());
			waitUntil(() -> threads.size() == 4, "not all threads take part");
		});
		return ret;
	}

	@Test
	void sleepsAlsoAfterAnInterrupt() {
		Crew crew = crew(2);
		everybody(crew, 2);
		helpers.get(0).interrupt();
		waitUntil(() -> !helpers.get(0).isInterrupted(), "it cannot sleep any more");
		assertEquals(2, everybody(crew, 2).size());
	}

	/** Then the server thread cannot nap, but it must still be patient. And other code may want to know about the interrupt. */
	@Test
	void waitsAlsoAfterAnInterrupt() {
		Crew crew = crew(2, 10 * SECOND);
		Thread server = Thread.currentThread();
		AtomicInteger waiting = new AtomicInteger(), calls = new AtomicInteger();
		server.interrupt();

		crew.share(2, part -> {
			if (Thread.currentThread() == server) {
				waitUntil(() -> waiting.get() > 0, "no helper came");
			} else {
				waiting.incrementAndGet();
				for (long end = System.nanoTime() + SECOND / 10; System.nanoTime() < end;) LockSupport.parkNanos(SECOND / 1000);
			}

			calls.incrementAndGet();
		});

		assertTrue(Thread.interrupted());
		assertEquals(2, calls.get());
	}

	@Test
	void isAloneUntilTheOwnerAsksForMore() {
		Set<Thread> threads = ConcurrentHashMap.newKeySet();
		AtomicInteger calls = new AtomicInteger();

		Crew.run(100, part -> {
			threads.add(Thread.currentThread());
			calls.incrementAndGet();
		});

		assertEquals(100, calls.get());
		assertEquals(Set.of(Thread.currentThread()), threads);
	}
}
