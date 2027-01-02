/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import weftfabric.runtime.areas.AreaThread;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;

/**
 * Describes a server thread that does not get on. This runs on another thread, so it never looks at the world: it reads
 * what the server thread noted, and only such fields of these objects as are final or hold an immutable value.
 */
final class StuckReport {
	private static final List<GarbageCollectorMXBean> COLLECTORS = ManagementFactory.getGarbageCollectorMXBeans();

	private final StringBuilder text = new StringBuilder();

	private StuckReport() { }

	/** The number of collections until now and the milliseconds they took, for one collector after the other. */
	static long[] collections() {
		long[] result = new long[2 * COLLECTORS.size()];

		for (int i = 0; i < COLLECTORS.size(); i++) {
			result[2 * i] = COLLECTORS.get(i).getCollectionCount();
			result[2 * i + 1] = COLLECTORS.get(i).getCollectionTime();
		}

		return result;
	}

	static String describe(Pass pass, long[] collectionsBefore) {
		StuckReport report = new StuckReport();
		report.addWork(pass);
		report.addMemory(collectionsBefore);
		report.addThreads(pass.thread.threadId());
		return report.text.toString();
	}

	private void addWork(Pass pass) {
		add("Phase", pass.phase);
		addIfPresent("Dimension", pass.level, level -> level.dimension().location());
		addIfPresent("Entity", pass.entity, entity -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()) + " #" + entity.getId() + " at " + entity.position());
		addIfPresent("Block entity", pass.blockEntity, blockEntity -> blockEntity.getType() + " at " + blockEntity.getPos().toShortString());
		addIfPresent("Scheduled", pass.pos, pos -> nameOf(pass.block) + " at " + pos.toShortString());
		int depth = Math.min(pass.depth, pass.functions.length);
		if (depth > 0) add("Functions", Arrays.stream(pass.functions, 0, depth).filter(Objects::nonNull).map(String::valueOf).collect(Collectors.joining(" > ")));
		addIfPresent("Command", pass.command, command -> command);
		addIfPresent("Waits for chunk", pass.awaited, chunk -> chunk.pos() + " in " + chunk.level().dimension().location() + " up to status " + chunk.status());

		for (Thread thread : Thread.getAllStackTraces().keySet()) {
			if (thread instanceof AreaThread areaThread) addIfPresent(thread.getName(), areaThread, AreaThread::describeWork);
		}

		text.append('\n');
	}

	private <T> void addIfPresent(String name, T noted, Function<T, Object> description) {
		if (noted == null) return;

		try {
			add(name, description.apply(noted));
		} catch (RuntimeException e) { // the server thread may go on meanwhile, and the rest of the report still counts
			add(name, e);
		}
	}

	private void addMemory(long[] collectionsBefore) {
		MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
		add("Heap", mebibytes(heap.getUsed()) + " used, " + mebibytes(heap.getCommitted()) + " reserved, " + mebibytes(heap.getMax()) + " allowed");

		for (MemoryPoolMXBean pool : ManagementFactory.getMemoryPoolMXBeans()) {
			if (pool.getType() == MemoryType.HEAP) add("  " + pool.getName(), mebibytes(pool.getUsage().getUsed()));
		}

		long[] collections = collections();

		for (int i = 0; i < COLLECTORS.size(); i++) {
			add(COLLECTORS.get(i).getName(), "%d times in this tick (%d ms), %d times since the start (%d ms)".formatted(collections[2 * i] - collectionsBefore[2 * i],
					collections[2 * i + 1] - collectionsBefore[2 * i + 1], collections[2 * i], collections[2 * i + 1]));
		}

		text.append('\n');
	}

	private void add(String name, Object value) {
		text.append(String.format("%-28s %s%n", name, value));
	}

	/** The server thread comes first. */
	private void addThreads(long serverThread) {
		// Not asking for the locks that each thread holds: for that the JVM would search the whole heap while every thread
		// stands still. The owner of a lock that somebody waits for is known without it.
		ThreadInfo[] threads = ManagementFactory.getThreadMXBean().dumpAllThreads(true, false);

		for (ThreadInfo thread : threads) {
			if (thread.getThreadId() == serverThread) addThread(thread);
		}

		for (ThreadInfo thread : threads) {
			if (thread.getThreadId() != serverThread && thread.getThreadId() != Thread.currentThread().threadId()) addThread(thread);
		}
	}

	private void addThread(ThreadInfo thread) {
		text.append('"').append(thread.getThreadName()).append("\" #").append(thread.getThreadId()).append(' ').append(thread.getThreadState());
		if (thread.getLockName() != null) text.append(" on ").append(thread.getLockName());
		if (thread.getLockOwnerName() != null) text.append(" owned by \"").append(thread.getLockOwnerName()).append("\" #").append(thread.getLockOwnerId());
		text.append('\n');
		StackTraceElement[] stack = thread.getStackTrace();

		for (int i = 0; i < stack.length; i++) {
			text.append("\tat ").append(stack[i]).append('\n');

			for (MonitorInfo monitor : thread.getLockedMonitors()) {
				if (monitor.getLockedStackDepth() == i) text.append("\t- locked ").append(monitor).append('\n');
			}
		}

		text.append('\n');
	}

	private static Object nameOf(Object block) {
		return block instanceof Fluid fluid ? BuiltInRegistries.FLUID.getKey(fluid) : BuiltInRegistries.BLOCK.getKey((Block) block);
	}

	private static String mebibytes(long bytes) {
		return (bytes >> 20) + " MiB";
	}
}
