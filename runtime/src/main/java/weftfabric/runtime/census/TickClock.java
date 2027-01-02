/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.util.Arrays;

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;

/**
 * Splits the time of the server thread into slots, one per {@link Part} and one per {@link LevelPart} of each
 * dimension. Exactly one slot runs at any moment, so nothing is counted twice and nothing is missing. During a sample
 * the time is also added up per cell of {@link AreaMap}.
 *
 * <p>The server thread has one. An area thread has one of its own, of which only the times per cell are used.
 */
final class TickClock {
	private static final Part[] PARTS = Part.values();
	private static final LevelPart[] LEVEL_PARTS = LevelPart.values();
	private static final long NOWHERE = Long.MIN_VALUE;

	private long[] slots = new long[Part.COUNT];
	private int running = slot(Part.WAITING);
	private long since;
	private boolean ticking;
	private boolean sampling;
	private long cell = NOWHERE;
	private final Long2LongOpenHashMap cells = new Long2LongOpenHashMap();

	static int slot(Part part) {
		return part.ordinal();
	}

	static int slot(int level, LevelPart part) {
		return Part.COUNT + level * LevelPart.COUNT + part.ordinal();
	}

	void startTick(long now) {
		ticking = true;
		change(Part.REST, now);
	}

	void endTick(long now) {
		ticking = false;
		change(Part.WAITING, now);
	}

	/** Starts the slot of a part. Saving or a function between two ticks counts as the packet or task that starts it. */
	int change(Part part, long now) {
		return change(part.isInTick() && !ticking ? running : slot(part), now);
	}

	/** Starts another slot and returns the one that ran until now, to go back to it later. */
	int change(int slot, long now) {
		long elapsed = now - since;
		since = now;
		int before = running;
		running = slot;

		if (before >= slots.length) slots = Arrays.copyOf(slots, before + LevelPart.COUNT);
		slots[before] += elapsed;
		if (sampling && cell != NOWHERE && isLocal(before)) cells.addTo(cell, elapsed);

		return before;
	}

	/** When the running slot started. */
	long lastChange() {
		return since;
	}

	/** Returns the nanoseconds per slot since the last call. */
	long[] takeSlots() {
		long[] taken = slots;
		slots = new long[taken.length];
		return taken;
	}

	boolean isSampling() {
		return sampling;
	}

	void startSample() {
		sampling = true;
		cell = NOWHERE;
		cells.clear();
	}

	/** From now on the time is spent in this cell. */
	void enterCell(long newCell, long now) {
		change(running, now);
		cell = newCell;
	}

	boolean isIn(long someCell) {
		return cell == someCell;
	}

	void leaveCell() {
		cell = NOWHERE;
	}

	/** What follows until the next {@link #enterCell} is no work at a place. */
	void leaveCell(long now) {
		change(running, now);
		leaveCell();
	}

	/** Returns the nanoseconds per cell since {@link #startSample}, to be used before the next sample starts. */
	Long2LongOpenHashMap endSample() {
		sampling = false;
		return cells;
	}

	private static boolean isLocal(int slot) {
		return slot < Part.COUNT ? PARTS[slot].local : LEVEL_PARTS[(slot - Part.COUNT) % LevelPart.COUNT].local;
	}
}
