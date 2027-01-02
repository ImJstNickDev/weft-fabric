/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

/**
 * What an area wants to change in the tables of its level. While areas run nobody changes these tables. When all stand, the
 * server thread does it for them, in the order of the areas and, for each of them, in the order of its turns.
 *
 * <p>Every note is complete in itself, so the turn that wrote it may still be going on.
 */
public final class Notes {
	private List<Runnable> open = new ArrayList<>(), spare = new ArrayList<>();
	/** The changes that the area itself has to see before they are made. */
	private final List<OwnChanges<?, ?>> own = new ArrayList<>();
	/** For the report. */
	private long count;

	/** Makes a change at once, or as soon as all areas stand if the calling thread is in the middle of a round. */
	public static void make(Runnable change) {
		Notes notes = ofTurn();

		if (notes == null) {
			change.run();
		} else {
			notes.add(change);
		}
	}

	/** The same for a change that has an answer. In the middle of a round the turn gets {@code answer}, so only where no turn needs it. */
	public static <T> T make(Supplier<T> change, T answer) {
		Notes notes = ofTurn();
		if (notes == null) return change.get();

		notes.add(change::get);
		return answer;
	}

	/** Null if the calling thread may change the tables of the level itself: in vanilla and at rest. */
	static @Nullable Notes ofTurn() {
		Here here = Here.get();
		return here == null || here.isAtRest() ? null : here.notes;
	}

	/** What the calling area has changed in this table since the last rest. Null if nothing, in vanilla and at rest. */
	@SuppressWarnings("unchecked")
	static <C extends OwnChanges<?, ?>> @Nullable C ownIn(Object table) {
		Notes notes = ofTurn();
		return notes == null ? null : (C) notes.find(table);
	}

	private @Nullable OwnChanges<?, ?> find(Object table) {
		for (int i = 0; i < own.size(); i++) {
			OwnChanges<?, ?> changes = own.get(i);
			if (changes.table == table) return changes;
		}

		return null;
	}

	void add(Runnable change) {
		open.add(change);
		count++;
	}

	/** Adds a change that the area has to see itself. */
	void add(Runnable change, OwnChanges<?, ?> seen) {
		if (find(seen.table) == null) own.add(seen);
		add(change);
	}

	/**
	 * Only when all stand: makes the changes of all areas. A change may cause others: at rest they are made at once, so none of
	 * them ends up here. If one of them fails, all others are made before its exception is thrown, because an entity that is
	 * missing in a table is lost.
	 */
	static void makeAll(List<Notes> areas) {
		for (Notes notes : areas) notes.own.clear();
		Throwable problem = null;

		for (Notes notes : areas) problem = notes.makeAll(problem);

		if (problem != null) Notes.<RuntimeException>rethrow(problem);
	}

	private @Nullable Throwable makeAll(@Nullable Throwable problem) {
		List<Runnable> notes = open;
		if (notes.isEmpty()) return problem;

		open = spare; // nobody may find the same note a second time
		spare = notes;

		for (Runnable note : notes) {
			try {
				note.run();
			} catch (Throwable e) {
				if (problem == null) problem = e;
			}
		}

		notes.clear();
		return problem;
	}

	boolean isEmpty() {
		return open.isEmpty();
	}

	long count() {
		return count;
	}

	@SuppressWarnings("unchecked")
	private static <T extends Throwable> void rethrow(Throwable problem) throws T {
		throw (T) problem;
	}
}
