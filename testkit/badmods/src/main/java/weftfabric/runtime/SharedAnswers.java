/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import weftfabric.badmods.Trace;

import net.minecraft.server.MinecraftServer;
import net.minecraft.util.thread.BlockableEventLoop;

/** What the features get that declare changes of the final code. */
public final class SharedAnswers {
	private static int ticks = 1_000_000;

	private SharedAnswers() { }

	public static int ticks(MinecraftServer server) {
		return ticks;
	}

	public static void ticks(MinecraftServer server, int value) {
		ticks = value;
	}

	/** A thread called "visitor" passes for the server thread. */
	public static Thread thread(BlockableEventLoop<?> loop) {
		Thread current = Thread.currentThread();
		return loop instanceof MinecraftServer server && current.getName().equals("visitor") ? server.getRunningThread() : current;
	}

	public static Map<String, Integer> safe(Map<String, Integer> original) {
		return new ConcurrentHashMap<>(original);
	}

	public static void beforeWrite(MinecraftServer server) {
		Trace.run("shared: asked before a write");
	}

	/** Code outside of the class that has the field cannot name its type. */
	public static void beforeHiddenWrite(Object tracker) {
		Trace.run("shared: asked by a hidden class");
	}

	/** The last three are only for features that have to go off. */
	public static void never(Object owner) {
		Trace.run("shared: changed by a feature that is off");
	}

	public static int neverRead(Object owner) {
		return 0;
	}

	public static void never(Object owner, int value) {
		never(owner);
	}
}
