/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** What ends the program if nothing else can. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class DeadlineTest {
	private static final Duration SHORT = Duration.ofMillis(50), LONG = Duration.ofHours(1);

	@TempDir
	private Path server;
	private final BlockingQueue<String> ends = new LinkedBlockingQueue<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void start() {
		Guard.start(server.resolve("areas-stopped.txt"));
	}

	/** Other tests let areas run. */
	@AfterEach
	void forget() throws IOException {
		Files.deleteIfExists(server.resolve("areas-stopped.txt"));
		Guard.start(server.resolve("areas-stopped.txt"));
	}

	private Thread watch(Deadline deadline) {
		return Thread.ofPlatform().daemon().start(deadline);
	}

	@Test
	void nothingHappensWithoutAFault() throws InterruptedException {
		Deadline deadline = new Deadline(SHORT, SHORT, ends::add, () -> ends.add("a round stands"));
		Thread thread = watch(deadline);
		thread.join(200);
		assertTrue(thread.isAlive());
		assertEquals(0, ends.size());
	}

	@Test
	void aRoundMayNotStandForEver() throws InterruptedException {
		BlockingQueue<Deadline> made = new LinkedBlockingQueue<>();
		Deadline deadline = new Deadline(SHORT, LONG, ends::add, () -> {
			ends.add("a round stands");
			made.element().start();
		});
		made.add(deadline);
		watch(deadline);

		deadline.startRound();
		deadline.endRound();
		Thread.sleep(200);
		assertEquals(0, ends.size());

		deadline.startRound();
		assertEquals("a round stands", ends.take());
		assertTrue(ends.take().contains("did not end"));
	}

	@Test
	void aTickMayNotStandForEver() throws InterruptedException {
		Deadline deadline = new Deadline(SHORT, LONG, ends::add, () -> ends.add("a round stands"));
		watch(deadline);
		deadline.start();
		assertTrue(ends.take().contains("did not end"));
	}

	@Test
	void afterASurpriseOnlyTheTickIsWatched() throws InterruptedException {
		Deadline deadline = new Deadline(LONG, SHORT, ends::add, () -> ends.add("a round stands"));
		Thread thread = watch(deadline);
		deadline.start();
		deadline.endTick();
		thread.join();
		assertEquals(0, ends.size());
	}

	@Test
	void afterADamageTheServerHasToStop() throws InterruptedException {
		Guard.report(Crossing.Kind.FAULT_B, () -> "two cows are one", null);
		Deadline deadline = new Deadline(LONG, SHORT, ends::add, () -> ends.add("a round stands"));
		watch(deadline);
		deadline.start();
		deadline.endTick();
		assertTrue(ends.take().contains("did not stop"));
	}

	/** The server thread would wait for it without end, and nobody would know why. */
	@Test
	void theDeathOfAnAreaThreadIsADamage() throws Exception {
		AreaThreads threads = new AreaThreads();
		Round.Part part = new Round.Part() {
			@Override
			public boolean turn() {
				return false;
			}

			@Override
			public void leave() {
				throw new StackOverflowError("for the test");
			}

			@Override
			public int order() {
				return 0;
			}
		};
		Round[] round = new Round[1];
		Thread game = Thread.ofPlatform().daemon().start(() -> {
			round[0] = new Round(new Round.Part[] {part}, threads.wake(1), new Round.Rest() {
				@Override
				public void begin() { }

				@Override
				public boolean end() {
					return true;
				}
			});
			threads.run(round[0]);
		});

		while (Guard.damages() == 0) Thread.sleep(1);
		game.join(100);
		assertTrue(game.isAlive());
		while (!Files.exists(server.resolve("areas-stopped.txt"))) Thread.sleep(1);
		assertTrue(Files.readString(server.resolve("areas-stopped.txt")).contains("weft-fabric area thread 1 has died"));

		Field done = Round.class.getDeclaredField("done"); // let the other one go, or it takes time from the next tests
		done.setAccessible(true);
		((AtomicInteger) done.get(round[0])).incrementAndGet();
		game.join();
		threads.sleep();
	}

	@Test
	void hearsWhatTheGameOnlyLogs() {
		List<String> texts;

		try (LoggedProblems logged = LoggedProblems.listen()) {
			org.slf4j.LoggerFactory.getLogger("net.minecraft.Storage").warn("Failed to save {}", "a player", new IllegalStateException("full"));
			org.slf4j.LoggerFactory.getLogger("net.minecraft.Storage").info("Saved");
			for (int i = 0; i < 100; i++) org.slf4j.LoggerFactory.getLogger("net.minecraft.Storage").error("again");
			texts = logged.texts();
		}

		assertEquals(20, texts.size());
		assertEquals("Failed to save a player: java.lang.IllegalStateException: full", texts.get(0));
		assertEquals("again", texts.get(1));
	}
}
