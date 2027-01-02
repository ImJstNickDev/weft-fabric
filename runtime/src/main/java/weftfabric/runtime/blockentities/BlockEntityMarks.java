/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.function.LongPredicate;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

/**
 * Notes beside the list of ticking block entities of one level, in the same order: does this one sleep, and in which chunk
 * is it. To ask the block entity itself, the processor has to wait for the memory several times. The loop of the game stays
 * as it is and only gets an iterator that leaves out those for which it would do nothing.
 *
 * <p>The loop runs on the server thread. A turn of an entity can wake a block entity of its own area, also while other areas
 * run: that only writes the note of this one, and the places in the list do not change meanwhile.
 */
public final class BlockEntityMarks {
	private static final byte ASLEEP = 0;
	private static final byte AWAKE = 1;
	/** Awake, and falls asleep after a visit if it has nothing to do. */
	private static final byte QUIET = 2;
	/** Wherever it is: it wants to leave the list, or it is of an unknown kind. */
	private static final byte ALWAYS = 3;

	private final List<TickingBlockEntity> tickers;
	private final LongPredicate isTicking;
	private final @Nullable Verify verify;

	/** Always rising, so that an entry finds its place again after others have left the list. */
	private long[] numbers = new long[64];
	private long[] chunks = new long[64];
	private byte[] marks = new byte[64];
	private int size;
	private long lastNumber;

	public BlockEntityMarks(List<TickingBlockEntity> tickers, LongPredicate isTicking, @Nullable Verify verify) {
		this.tickers = tickers;
		this.isTicking = isTicking;
		this.verify = verify;
	}

	/** The game only adds to the end of the list, and never during the loop. */
	public Iterator<TickingBlockEntity> walk() {
		if (tickers.size() < size) size = 0; // somebody else has taken something out
		while (size < tickers.size()) add(tickers.get(size));
		return new Walk();
	}

	private void add(TickingBlockEntity ticker) {
		if (size == marks.length) {
			numbers = Arrays.copyOf(numbers, size * 2);
			chunks = Arrays.copyOf(chunks, size * 2);
			marks = Arrays.copyOf(marks, size * 2);
		}

		int index = size++;
		numbers[index] = ++lastNumber;

		if (ticker instanceof Marked entry) {
			entry.weft$setPlace(this, lastNumber);
			look(index, entry);
		} else {
			marks[index] = ALWAYS;
		}
	}

	public void lookAgain(Marked entry) {
		int index = Arrays.binarySearch(numbers, 0, size, entry.weft$number());
		if (index >= 0) look(index, entry);
	}

	private void look(int index, Marked entry) {
		TickingBlockEntity ticker = entry.weft$ticker();

		if (ticker.isRemoved()) {
			marks[index] = ALWAYS;
			return;
		}

		BlockPos pos = ticker.getPos();

		if (pos == null) { // only Lithium's ticker for sleep has no position, and it is never asked for anything else
			marks[index] = ASLEEP;
			return;
		}

		chunks[index] = ChunkPos.asLong(pos);
		Quiet quiet = quiet(entry);
		if (quiet != null) quiet.weft$setEntry(entry);
		marks[index] = quiet == null ? AWAKE : QUIET;
	}

	private static @Nullable Quiet quiet(Marked entry) {
		return entry.weft$ticker() instanceof QuietTicker ticker ? ticker.weft$quiet() : null;
	}

	private void remove(int index) {
		tickers.remove(index);
		int after = --size - index;
		System.arraycopy(numbers, index + 1, numbers, index, after);
		System.arraycopy(chunks, index + 1, chunks, index, after);
		System.arraycopy(marks, index + 1, marks, index, after);
	}

	/** Every mark is read at the moment when its turn comes, because each block entity can wake others. */
	private final class Walk implements Iterator<TickingBlockEntity> {
		private int next;
		private int last = -1;
		private boolean isWanted;

		/** Lithium's loop remembers the last chunk that ticks in the same way, and begins with 0 as well. To visit too many is harmless. */
		private long tickingChunk;
		private long quietChunk;
		private boolean hasQuietChunk;

		@Override
		public boolean hasNext() {
			if (last >= 0 && marks[last] == QUIET) {
				Quiet quiet = quiet((Marked) tickers.get(last));
				if (quiet != null && quiet.weft$hasNothingToDo()) marks[last] = ASLEEP;
			}

			for (; next < size; next++) {
				isWanted = isWanted(next);
				if (isWanted) return true;

				if (verify != null) {
					verify(next);
					return true;
				}
			}

			return false;
		}

		private boolean isWanted(int index) {
			if (marks[index] == ASLEEP) return false;
			if (marks[index] == ALWAYS) return true;
			long chunk = chunks[index];
			if (chunk == tickingChunk) return true;
			if (hasQuietChunk && chunk == quietChunk) return false;

			if (isTicking.test(chunk)) {
				tickingChunk = chunk;
				return true;
			}

			quietChunk = chunk;
			hasQuietChunk = true;
			return false;
		}

		/** The loop asks hasNext before every call. */
		@Override
		public TickingBlockEntity next() {
			if (isWanted) hasQuietChunk = false; // its turn can change which chunks tick
			last = next++;
			return tickers.get(last);
		}

		@Override
		public void remove() {
			BlockEntityMarks.this.remove(last);
			next = last;
			last = -1;
		}

		private void verify(int index) {
			Marked entry = (Marked) tickers.get(index);
			verify.compare(hasTurn(index, entry), false, () -> entry.getType() + " at " + entry.getPos() + " was left out with mark " + marks[index]);
		}

		private boolean hasTurn(int index, Marked entry) {
			if (entry.isRemoved() || entry.weft$number() != numbers[index]) return true;
			BlockPos pos = entry.getPos();
			if (pos == null || !isTicking.test(ChunkPos.asLong(pos))) return false;
			Quiet quiet = quiet(entry);
			return quiet == null || !quiet.weft$hasNothingToDo();
		}
	}
}
