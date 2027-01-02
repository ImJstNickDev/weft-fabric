/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

/**
 * Tables with work for later in the tick: block events, the tickers of block entities, chunks that have to be sent or saved,
 * and chunks with scheduled ticks. The game works them off at rest and looks at them nowhere else. So in the middle of a round
 * nobody misses what is only noted, not even the area that has put it in.
 *
 * <p>Each of them takes the place of one table of the game and is of the same kind, so it has the same order.
 */
public final class WorkLists {
	private WorkLists() { }

	/** {@code ServerLevel.blockEvents}. */
	public static <T> ObjectLinkedOpenHashSet<T> events(ObjectLinkedOpenHashSet<T> table) {
		return Areas.FORM == null ? table : new Events<>(table);
	}

	/** {@code Level.blockEntityTickers} and {@code pendingBlockEntityTickers}. */
	public static <T> List<T> tickers(List<T> table) {
		return Areas.FORM == null ? table : new Tickers<>(table);
	}

	/** {@code ServerChunkCache.chunkHoldersToBroadcast}. */
	public static <T> Set<T> changedChunks(Set<T> table) {
		return Areas.FORM == null ? table : new ChangedChunks<>(table);
	}

	/** {@code ChunkMap.chunksToEagerlySave}. */
	public static LongSet unsavedChunks(LongSet table) {
		return Areas.FORM == null ? table : new UnsavedChunks(table);
	}

	/** {@code LevelTicks.nextTickForContainer}. */
	public static Long2LongMap nextTicks(Long2LongMap table) {
		return Areas.FORM == null ? table : new NextTicks(table);
	}

	static final class Events<T> extends ObjectLinkedOpenHashSet<T> {
		Events(ObjectLinkedOpenHashSet<T> table) {
			super(table);
		}

		@Override
		public boolean add(T event) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.add(event);

			notes.add(() -> super.add(event));
			return true;
		}
	}

	static final class Tickers<T> extends ArrayList<T> {
		Tickers(List<T> table) {
			super(table);
		}

		@Override
		public boolean add(T ticker) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.add(ticker);

			notes.add(() -> super.add(ticker));
			return true;
		}
	}

	static final class ChangedChunks<T> extends ReferenceOpenHashSet<T> {
		ChangedChunks(Set<T> table) {
			super(table);
		}

		@Override
		public boolean add(T chunk) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.add(chunk);

			notes.add(() -> super.add(chunk));
			return true;
		}
	}

	static final class UnsavedChunks extends LongLinkedOpenHashSet {
		UnsavedChunks(LongSet table) {
			super(table);
		}

		@Override
		public boolean add(long chunk) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.add(chunk);

			notes.add(() -> super.add(chunk));
			return true;
		}
	}

	/** A sponge that takes the ticks out of a place asks for nothing either, it only says what comes next in the chunk. */
	static final class NextTicks extends Long2LongOpenHashMap {
		NextTicks(Long2LongMap table) {
			super(table);
			defaultReturnValue(table.defaultReturnValue());
		}

		@Override
		public long put(long chunk, long tick) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.put(chunk, tick);

			notes.add(() -> super.put(chunk, tick));
			return defaultReturnValue();
		}

		@Override
		public long remove(long chunk) {
			Notes notes = Notes.ofTurn();
			if (notes == null) return super.remove(chunk);

			notes.add(() -> super.remove(chunk));
			return defaultReturnValue();
		}
	}
}
