/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.internetredstone;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

@Timeout(20)
class HandOverTest {
	private static final long LONG = TimeUnit.SECONDS.toNanos(15);
	private static final long SHORT = TimeUnit.MILLISECONDS.toNanos(100);

	private final ExecutorService server = Executors.newSingleThreadExecutor(task -> new Thread(task, "server"));
	private final List<String> events = Collections.synchronizedList(new ArrayList<>());

	@AfterEach
	void stop() {
		server.shutdownNow();
	}

	private void event(String what) {
		events.add(what + " on " + Thread.currentThread().getName());
	}

	private void work() {
		event("change");
		HandOver.answer(() -> event("answer"));
		event("cleanup");
	}

	private List<String> expected() {
		return List.of("change on server", "cleanup on server", "answer on " + Thread.currentThread().getName());
	}

	@Test
	void theServerWorksAndTheCallerAnswers() throws Throwable {
		assertTrue(HandOver.run(server, () -> false, LONG, this::work));
		assertEquals(expected(), events);
	}

	@Test
	void anAnswerOutsideOfTheWorkIsSentAtOnce() {
		HandOver.answer(() -> event("answer"));
		assertEquals(1, events.size());
	}

	@Test
	void theCallerGetsTheExceptionAfterTheAnswer() {
		RuntimeException problem = new RuntimeException();
		RuntimeException thrown = assertThrows(RuntimeException.class, () -> HandOver.run(server, () -> false, LONG, () -> {
			work();
			throw problem;
		}));

		assertSame(problem, thrown);
		assertEquals(expected(), events);
	}

	@Test
	void aBusyServerDoesNotDoTheWorkLater() throws Throwable {
		CountDownLatch busy = new CountDownLatch(1);
		server.execute(() -> await(busy));
		assertFalse(HandOver.run(server, () -> false, SHORT, this::work));

		busy.countDown();
		server.submit(() -> { }).get();
		assertEquals(List.of(), events);
	}

	@Test
	void workThatHasStartedIsAnswered() throws Throwable {
		assertTrue(HandOver.run(server, () -> false, SHORT, () -> {
			await(new CountDownLatch(1));
			work();
		}));
		assertEquals(expected(), events);
	}

	@Test
	void aStoppedServerIsNotWaitedFor() throws Throwable {
		assertFalse(HandOver.run(task -> { }, () -> true, LONG, this::work));
		assertEquals(List.of(), events);
	}

	/** Waits half a second at most. */
	private static void await(CountDownLatch latch) {
		try {
			latch.await(500, TimeUnit.MILLISECONDS);
		} catch (InterruptedException e) {
			throw new IllegalStateException(e);
		}
	}
}
