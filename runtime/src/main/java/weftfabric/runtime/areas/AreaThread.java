/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import org.jetbrains.annotations.Nullable;

import net.minecraft.server.MinecraftServer;

/** A thread that can run the turns of an area. */
public final class AreaThread extends Thread {
	/** The area for which it works at the moment. */
	@Nullable Here here;
	/** Its place in the round that is going on. */
	@Nullable Round.Worker worker;

	public AreaThread(Runnable work) {
		super(work);
	}

	/** Whether the calling thread runs the game: the server thread or an area thread. The others load and make chunks, or serve the network. */
	public static boolean isInGame(MinecraftServer server) {
		return Thread.currentThread() instanceof AreaThread || server.isSameThread();
	}

	/** For somebody who finds the server stuck. Any thread may ask, so the answer can be out of date. */
	public String describeWork() {
		Here now = here;
		return now == null ? "waits for work" : now.describeTurn();
	}

	/** Fails on any other thread. */
	static AreaThread current() {
		return (AreaThread) Thread.currentThread();
	}
}
