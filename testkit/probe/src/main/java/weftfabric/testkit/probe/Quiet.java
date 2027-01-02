/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.LockSupport;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

/** Waits until no other thread works for the game any more, so that no tick depends on how fast those threads are. */
public final class Quiet {
	private static final long LIMIT = TimeUnit.SECONDS.toNanos(60);
	/** ScalableLux has its own threads and forgets a task as soon as it hands it to them. */
	private static final String LIGHT_THREADS = "scalablelux-";
	private static List<Thread> lightThreads = List.of();
	/** Has a permit as long as a light thread is about to wake up. */
	private static Semaphore lightTasks = new Semaphore(0);
	private static final Set<String> PLACES = ConcurrentHashMap.newKeySet();
	/** How many threads wait for the pools in a way that we know. */
	private static final AtomicInteger WAITING = new AtomicInteger();
	/** Every thread that had turns beside others. */
	private static final Set<Thread> AREA_THREADS = ConcurrentHashMap.newKeySet();
	private static final String ENGINE = "weftfabric.";

	private Quiet() {
	}

	/** From now on the threads of the pools only work while the server thread waits for them, one after the other. */
	static void takeTurns(MinecraftServer server) {
		CountedPool.takeTurns(true);
		Thread helper = new Thread(() -> help(server.getRunningThread()), "weft-testkit-turns");
		helper.setDaemon(true);
		helper.start();
	}

	/** This thread runs areas, so it can wait for a worker like the server thread. */
	static void watch(Thread areaThread) {
		AREA_THREADS.add(areaThread);
	}

	/**
	 * Somewhere the server thread waits for a worker without telling us, and that one waits for its turn. The run goes on,
	 * but how many tasks get their turn now is a matter of luck, so each such place is worth a hook.
	 */
	private static void help(Thread server) {
		for (int stuck = 0; CountedPool.isInTurns(); LockSupport.parkNanos(200_000)) {
			Thread waiting = WAITING.get() == 0 && CountedPool.isAnyWaiting() ? findWaiting(server) : null;
			stuck = waiting == null ? 0 : stuck + 1;

			if (stuck > 2) {
				note(waiting.getStackTrace());
				CountedPool.runNext();
			}
		}
	}

	@Nullable
	private static Thread findWaiting(Thread server) {
		if (!Engine.isRoundOpen()) return server.getState() == Thread.State.RUNNABLE ? null : server;
		if (isWaiting(server)) return server;

		for (Thread thread : AREA_THREADS) {
			if (isWaiting(thread)) return thread;
		}

		return null;
	}

	/** While areas run, most threads that stand wait for each other or sleep because of {@link Pressure}. That ends without us. */
	private static boolean isWaiting(Thread thread) {
		Thread.State state = thread.getState();
		if (state != Thread.State.WAITING && state != Thread.State.TIMED_WAITING) return false;

		Object reason = LockSupport.getBlocker(thread);
		return reason == null || !(reason instanceof Class<?> type ? type : reason.getClass()).getName().startsWith(ENGINE);
	}

	private static void note(StackTraceElement[] frames) {
		String place = Arrays.stream(frames).filter(frame -> !frame.getClassName().startsWith("java.")).limit(4).map(StackTraceElement::toString).collect(Collectors.joining(" < "));

		if (PLACES.add(place)) {
			System.out.println("weft-testkit: the server thread waits for a worker in " + place);
		}
	}

	/** Runs everything that waits for the server thread until nothing is left and all workers are idle. */
	static void await(MinecraftServer server) {
		await(server, server::pollTask);
	}

	/**
	 * The server thread waits for one chunk in the middle of a tick. Until it is there the game also works on others, and on
	 * how many depends on the speed of the workers. So here it works on everything that was asked for.
	 */
	public static void awaitChunks(MinecraftServer server, BooleanSupplier queue) {
		if (CountedPool.isInTurns() && server.isSameThread()) {
			await(server, queue);
		}
	}

	/** The server thread waits for one thing that a worker reads from the disk. */
	public static void awaitWorkers() {
		if (CountedPool.isInTurns()) {
			WAITING.incrementAndGet();

			while (CountedPool.runNext()) {
				Thread.onSpinWait();
			}

			WAITING.decrementAndGet();
		}
	}

	private static void await(MinecraftServer server, BooleanSupplier queue) {
		WAITING.incrementAndGet();

		try {
			awaitAll(server, queue);
		} finally {
			WAITING.decrementAndGet();
		}
	}

	private static void awaitAll(MinecraftServer server, BooleanSupplier queue) {
		long progress = System.nanoTime();

		// Twice in a row: work that ended after the first look at the queues is in one of them at the second look.
		for (int calm = 0; calm < 2; calm++) {
			for (ServerLevel level : server.getAllLevels()) {
				level.getChunkSource().getLightEngine().tryScheduleUpdate(); // the queue of one level only does this for its own light
			}

			if (runQueue(server, queue)) {
				progress = System.nanoTime();
				calm = -1;
			}

			while (findLightThread() == null && CountedPool.runNext()) {
				progress = System.nanoTime();
				calm = -1;
			}

			String busy = findBusy(server);

			if (busy != null) {
				calm = -1;
				LockSupport.parkNanos(10_000);

				if (System.nanoTime() - progress > LIMIT) {
					System.out.println("weft-testkit: " + busy + " did not come to rest");
					System.out.flush();
					Runtime.getRuntime().halt(1); // an exception would get lost in a command
				}
			}
		}
	}

	private static boolean runQueue(MinecraftServer server, BooleanSupplier queue) {
		boolean worked = false;
		server.blockingCount++; // like in managedBlock: otherwise a new task may wait for three ticks

		try {
			while (queue.getAsBoolean()) {
				worked = true;
			}
		} finally {
			server.blockingCount--;
		}

		return worked;
	}

	@Nullable
	private static String findBusy(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getChunkSource().getLightEngine().hasLightWork()) {
				return "the light of " + level.dimension().location();
			}
		}

		return CountedPool.isAnyBusy() ? "a task in a thread pool" : findLightThread();
	}

	@Nullable
	private static String findLightThread() {
		for (Thread thread : lightThreads) {
			Thread.State state = thread.getState();

			if (state == Thread.State.RUNNABLE || state == Thread.State.BLOCKED) {
				return thread.getName();
			}
		}

		return lightTasks.availablePermits() > 0 ? "a light task" : null;
	}

	/** The threads exist as soon as one chunk has its light. */
	static void findLightThreads() throws ReflectiveOperationException {
		lightThreads = Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().startsWith(LIGHT_THREADS)).toList();

		for (Thread thread : lightThreads) {
			Field manager = thread.getClass().getDeclaredField("executorManager");
			manager.setAccessible(true);
			lightTasks = (Semaphore) manager.getType().getField("waitObj").get(manager.get(thread));
		}
	}
}
