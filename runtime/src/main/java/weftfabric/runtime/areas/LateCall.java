/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadMXBean;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

/**
 * What has to be true when a turn stands still in the middle and the server thread does something for it. A turn must never
 * lose what it is doing, so if one of these is broken, that is only reported and the call is made all the same.
 *
 * <ol>
 * <li>The turn holds no lock. Somebody who waits for it never comes to the end of his turn, and then all wait for ever.
 * <li>No item transaction of Fabric is open, unless it waits for a chunk. The server thread would know nothing of the
 * transaction: what the call moves would stay moved when the turn takes everything back.
 * <li>The call changes nothing around another turn that stands in the middle as well.
 * </ol>
 */
final class LateCall {
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	/** They are a part of Fabric API, which a server can do without. */
	private static final boolean HAS_TRANSACTIONS = LateCall.class.getResource("/net/fabricmc/fabric/api/transfer/v1/transaction/Transaction.class") != null;

	private LateCall() { }

	/**
	 * On the thread of the turn, before it waits.
	 *
	 * @param crossing null if the engine itself needs something
	 */
	static void check(Here here, @Nullable Crossing crossing) {
		try {
			String lock = heldLock();
			if (lock != null) Guard.report(Crossing.Kind.FAULT_A, () -> here.describeTurn() + " has to wait for the server thread and holds the lock " + lock, null);

			if (HAS_TRANSACTIONS && crossing != null && crossing != Crossing.MISSING_CHUNK && Transaction.isOpen()) {
				Guard.report(Crossing.Kind.FAULT_B, () -> here.describeTurn() + ' ' + crossing.text + " while an item transaction is open", null);
			}
		} catch (Throwable e) {
			Guard.report(Crossing.Kind.FAULT_A, () -> "Nobody knows whether " + here.describeTurn() + " may wait for the server thread", e);
		}
	}

	/** All threads have to stand for a moment to find that out, but that they have to do for the call as well. */
	private static @Nullable String heldLock() {
		MonitorInfo[] locks = THREADS.getThreadInfo(new long[] {Thread.currentThread().threadId()}, true, false)[0].getLockedMonitors();
		return locks.length == 0 ? null : locks[0] + " in " + locks[0].getLockedStackFrame();
	}

	/** The server thread is about to change something while nobody is in the middle of a round. */
	static void touch(Crossing crossing, @Nullable Level level, BlockPos pos) {
		Here here = Here.get();
		if (here == null || !here.disturbsWaiting(level, pos.getX() >> 4, pos.getZ() >> 4)) return;

		Guard.report(Crossing.Kind.FAULT_B, () -> "a call for " + here.describeTurn() + ' ' + crossing.text + Guard.describe(level, pos.getX(), pos.getZ()) + ", where another turn waits in the middle", null);
	}
}
