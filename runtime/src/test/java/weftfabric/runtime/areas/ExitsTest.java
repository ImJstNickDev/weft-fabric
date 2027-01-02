/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.LambdaMetafactory;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;

/** What happens to tasks for the server that come from the middle of a turn. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ExitsTest {
	@TempDir
	private Path folder;

	private final TwoAreas areas = new TwoAreas();
	/** The thread that did a task. */
	private final AtomicReference<Thread> worker = new AtomicReference<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void makeLand() {
		Guard.start(folder.resolve("stopped.txt"));
		areas.land.join(0, 0, null);
		areas.land.join(TwoAreas.FAR, 0, null);
	}

	@AfterEach
	void forgetFaults() {
		Guard.start(folder.resolve("other.txt"));
	}

	private void work() {
		assertNull(worker.getAndSet(Thread.currentThread()));
	}

	/** A lambda like those that the JVM makes for the code of this class. */
	private static Runnable lambdaOf(Class<?> owner, Runnable work) {
		try {
			MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
			MethodType noArguments = MethodType.methodType(void.class);
			return (Runnable) LambdaMetafactory.metafactory(lookup, "run", MethodType.methodType(Runnable.class, Runnable.class), noArguments,
					lookup.findVirtual(Runnable.class, "run", noArguments), noArguments).getTarget().invoke(work);
		} catch (Throwable e) {
			throw new IllegalStateException(e);
		}
	}

	/** All methods of the game with which a turn can give the server something to do. */
	@Test
	void theServerThreadDoesWhatNobodyHasRead() {
		Thread serverThread = Thread.currentThread();
		DedicatedServer server = Hollow.server(serverThread);
		List<Consumer<Runnable>> ways = List.of(server::execute, server::executeIfPossible, server::executeBlocking, task -> assertTrue(server.submit(task).isDone()));

		for (AreaForm form : AreaForm.values()) {
			Guard.start(folder.resolve(form.toString()));

			areas.run(form, 2, member -> {
				if (member.number() != 0) return;

				Here mine = Here.get();
				Runnable task = () -> {
					assertSame(mine, Here.get());
					assertTrue(mine.isAtRest());
					work();
				};

				for (Consumer<Runnable> way : ways) {
					Exits.handOver(server, task, () -> {
						way.accept(task);
						return null;
					});
					assertSame(serverThread, worker.getAndSet(null), "done before the turn goes on");
				}

				assertEquals("answer", Exits.handOver(server, () -> server.submit(() -> mine.isAtRest() ? "answer" : "too early")).join());
			});

			assertFalse(Guard.isStopped(), form.toString());
			assertEquals(0, server.getPendingTasksCount());
		}
	}

	/** Without the exit the task stays in the queue while the server thread waits for the areas. */
	@Test
	void theGameItselfLetsTasksWait() {
		DedicatedServer server = Hollow.server(Thread.currentThread());

		areas.run(AreaForm.HAND, 2, member -> {
			server.execute(this::work);
			assertEquals(member.number() + 1, server.getPendingTasksCount());
		});

		assertNull(worker.get());
	}

	@Test
	void theTurnDoesWhatBelongsToItsPlace() {
		DedicatedServer server = Hollow.server(Thread.currentThread());

		for (AreaForm form : AreaForm.values()) {
			areas.run(form, 2, member -> {
				if (member.number() != 0) return;

				Exits.handOver(server, lambdaOf(ServerLevel.class, this::work), () -> {
					throw new AssertionError("it must not wait for anybody");
				});

				assertSame(Thread.currentThread(), worker.getAndSet(null));
				assertFalse(Here.get().isAtRest());
			});

			assertFalse(Guard.isStopped(), form.toString());
		}
	}

	@Test
	void everybodyElseIsLeftAlone() {
		DedicatedServer server = Hollow.server(Thread.currentThread());

		// the queue for chunks, from the middle of a turn
		areas.runOnAreaThreads(member -> {
			Thread turn = Thread.currentThread();
			assertSame(turn, Exits.handOver("chunks", Thread::currentThread));
		});

		// the server thread without a turn, and a thread of the network
		assertSame(Thread.currentThread(), Exits.handOver(server, Thread::currentThread));
		Thread network = new Thread(() -> Exits.handOver(server, () -> {
			work();
			return null;
		}));
		network.start();
		assertTrue(join(network));
		assertSame(network, worker.get());
		assertFalse(Guard.isStopped());
	}

	private static boolean join(Thread thread) {
		try {
			thread.join();
			return true;
		} catch (InterruptedException e) {
			return false;
		}
	}

	@Test
	void toWaitForAChunkIsNoFault() {
		for (AreaForm form : AreaForm.values()) {
			areas.run(form, 2, member -> {
				Here mine = Here.get();
				assertTrue(Exits.waitForChunk(mine::isAtRest));
				assertFalse(mine.isAtRest());
			});
		}

		assertFalse(Guard.isStopped());
		assertEquals("at once", Exits.waitForChunk(() -> "at once"));
	}
}
