/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.keptcounts;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongPredicate;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import weftfabric.runtime.areas.Notes;

import net.minecraft.world.level.ChunkPos;

/**
 * How many mobs of each kind are in each chunk of a level, and in all complete chunks together.
 *
 * <p>During the tick a mob that changes only puts itself on a list. The tables change in {@link #update}.
 */
final class ChunkCounts {
	/** One of so many mobs is looked at a second time in each update. */
	static final int LOOK_AGAIN = 64;
	/** A level that stands still has no updates, but chunks with mobs still come and go. */
	private static final int MOST_CHANGES = 8192;

	static final class Cell {
		final ChunkPos pos;
		final int[] mobs;
		private int all;
		/** A chunk that stops to be complete loses all its mobs at once, and with them this cell. */
		private boolean isComplete;

		private Cell(long chunk, int kinds) {
			pos = new ChunkPos(chunk);
			mobs = new int[kinds];
		}

		boolean isComplete() {
			return isComplete;
		}
	}

	private final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
	/** Those of which nobody knows yet that the chunk is complete. */
	private final Set<Cell> waiting = new ReferenceOpenHashSet<>();
	private final int[] complete;
	private final List<KeptMob> changes = new ArrayList<>();
	private final List<KeptMob> mobs = new ArrayList<>();
	private final Set<KeptMob> asked = new ReferenceOpenHashSet<>();
	private final Set<KeptMob> charging = new ReferenceOpenHashSet<>();
	private int next;

	ChunkCounts(int kinds) {
		complete = new int[kinds];
	}

	/** Also for a new mob, and for one that is gone. The mob waits for the next update, in the middle of a round first of all until all areas stand. */
	void changed(KeptMob mob) {
		if (mob.isQueued) return;

		mob.isQueued = true;
		Notes.make(() -> {
			changes.add(mob);
			if (changes.size() >= MOST_CHANGES) applyChanges();
		});
	}

	private void queue(KeptMob mob) {
		mob.isQueued = true;
		changes.add(mob);
	}

	/** @param missed gets every mob whose number was wrong, although nobody told us */
	void update(LongPredicate isComplete, Consumer<KeptMob> missed) {
		for (KeptMob mob : asked) {
			if (!mob.isQueued && mob.isDifferent()) queue(mob);
		}

		for (int i = Math.min(mobs.size(), mobs.size() / LOOK_AGAIN + 1); i > 0; i--) {
			if (next >= mobs.size()) next = 0;
			lookAgain(mobs.get(next++), isComplete, missed);
		}

		applyChanges();
		waiting.removeIf(cell -> {
			if (isComplete.test(cell.pos.toLong())) setComplete(cell, true);
			return cell.isComplete;
		});
	}

	private void lookAgain(KeptMob mob, LongPredicate isComplete, Consumer<KeptMob> missed) {
		if (mob.isQueued) return;

		if (mob.isDifferent()) {
			queue(mob);
			missed.accept(mob);
		} else if (mob.counts) {
			Cell cell = cells.get(mob.chunk);
			if (!cell.isComplete || isComplete.test(mob.chunk)) return;

			setComplete(cell, false);
			waiting.add(cell);
			missed.accept(mob);
		}
	}

	private void setComplete(Cell cell, boolean isComplete) {
		cell.isComplete = isComplete;

		for (int kind = 0; kind < complete.length; kind++) {
			complete[kind] += isComplete ? cell.mobs[kind] : -cell.mobs[kind];
		}
	}

	/** First all are taken out. This way no cell outlives the moment in which its chunk had no mobs. */
	private void applyChanges() {
		for (KeptMob mob : changes) {
			if (mob.counts) add(mob.chunk, mob.kind, -1);
			mob.counts = false;
		}

		for (KeptMob mob : changes) {
			mob.isQueued = false;

			if (mob.isGone) {
				if (mob.index >= 0) forget(mob);
				continue;
			}

			if (mob.index < 0) remember(mob);
			if (!mob.countsNow()) continue;

			mob.counts = true;
			mob.chunk = mob.chunkNow();
			add(mob.chunk, mob.kind, 1);
		}

		changes.clear();
	}

	private void add(long chunk, int kind, int change) {
		Cell cell = cells.get(chunk);

		if (cell == null) {
			cell = new Cell(chunk, complete.length);
			cells.put(chunk, cell);
			waiting.add(cell);
		}

		cell.mobs[kind] += change;
		cell.all += change;
		if (cell.isComplete) complete[kind] += change;

		if (cell.all == 0) {
			cells.remove(chunk);
			waiting.remove(cell);
		}
	}

	private void remember(KeptMob mob) {
		mob.index = mobs.size();
		mobs.add(mob);
		if (mob.isAsked) asked.add(mob);
		if (mob.mayCharge) charging.add(mob);
	}

	private void forget(KeptMob mob) {
		KeptMob last = mobs.removeLast();

		if (last != mob) {
			mobs.set(mob.index, last);
			last.index = mob.index;
		}

		mob.index = -1;
		asked.remove(mob);
		charging.remove(mob);
	}

	/** In all complete chunks. */
	int total(int kind) {
		return complete[kind];
	}

	Collection<Cell> cells() {
		return cells.values();
	}

	Collection<KeptMob> charging() {
		return charging;
	}
}
