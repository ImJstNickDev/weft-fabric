/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import net.minecraft.world.item.ItemStack;

/**
 * Stops a turn right after it has changed the number of items in a stack, as if it had come to an exit there. Often that is
 * between "take" and "put". Meanwhile the server thread takes the items of other areas away for a moment and brings them back.
 *
 * <p>Nobody may notice that, because all others stand between two turns. If one of them goes on, it finds its chests empty and
 * fills them, and then the old items come back: this is how another server doubled nearly every shulker box that a dispenser
 * placed. Areas that stand in the middle of a turn themselves are left alone, because no call may touch those.
 */
public final class LateCalls {
	private static final int EVERY = Scenario.CURRENT == null ? 0 : Scenario.CURRENT.lateCalls;
	/** How many boxes of the scenario lose their items at a time. */
	private static final int BOXES = 4;
	private static final long AWAY = TimeUnit.MICROSECONDS.toNanos(50);
	private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
	/** Changes of stacks in the turns of a thread since its last call. */
	private static final ThreadLocal<int[]> CHANGES = ThreadLocal.withInitial(() -> new int[1]);
	/** Only the server thread. */
	private static int next;

	/** Implemented by every stack of items. */
	public interface Stack {
		void weft$setCountOnly(int count);
	}

	private LateCalls() {
	}

	public static void stackChanged() {
		if (EVERY == 0 || !Engine.isInTurn()) return;

		int[] changes = CHANGES.get();
		if (++changes[0] < EVERY || holdsLock()) return;

		changes[0] = 0;
		Engine.callAtRest(LateCalls::takeAwayAndBringBack);
	}

	/** No exit is there, so nobody may stop there either: somebody who waits for the lock would never come to the end of his turn. */
	private static boolean holdsLock() {
		return THREADS.getThreadInfo(new long[] {Thread.currentThread().threadId()}, true, false)[0].getLockedMonitors().length > 0;
	}

	private static void takeAwayAndBringBack() {
		LevelEvents events = LevelEvents.of(Engine.level());
		if (events == null) return;

		List<ItemStack> stacks = new ArrayList<>();
		for (int i = 0; i < BOXES; i++) stacks.addAll(events.boxes.stacks(next++));
		int[] counts = stacks.stream().mapToInt(ItemStack::getCount).toArray();
		for (ItemStack stack : stacks) change(stack, 0);
		for (long start = System.nanoTime(); System.nanoTime() - start < AWAY;) Thread.onSpinWait();
		for (int i = 0; i < counts.length; i++) change(stacks.get(i), counts[i]);
	}

	/** Without a word to Lithium, which stops to listen to a stack that becomes empty, and would never hear that it is back. */
	private static void change(ItemStack stack, int count) {
		if (!stack.isEmpty() || count > 0) ((Stack) (Object) stack).weft$setCountOnly(count);
	}
}
