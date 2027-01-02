/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Finds out whether two areas touch the same thing in the same round while one of them changes it. That is a race, also if
 * only one thread has run them one after the other: with more threads nobody knows what comes out.
 *
 * <p>{@link TouchedClasses} gives every field that can change a mark, and every use of the field a call to this class. A mark
 * says which area has used the field in which round, so most uses only compare two numbers. A collection has one mark for
 * everything in it, and because the JDK gets no more fields, these marks are in a table here.
 *
 * <p>What happens at rest does not count, because then all others stand: notes, late calls and turns alone. Two uses with the same
 * lock do not count either. And each area has its own thread locals, as if it had a thread of its own.
 *
 * <p>Only the thread that has the turns is watched, and there may be only one. All others that come here leave at once.
 */
public final class Touch {
	/** A mark has the number of the round in the bits from here on, and below it the area, counted from 1 in every round. */
	private static final int ROUND = 12, AREA = 2;
	private static final int AREAS = (1 << ROUND - AREA) - 1, FLAGS = (1 << AREA) - 1;
	/** In a mark: it was changed. */
	private static final int WRITTEN = 1;
	/** In {@link #now}: the turn has a lock. In a mark without an area: look into {@link #LOCKED}. Without this flag such a mark means that several areas have read it. */
	private static final int LOCK = 2;
	/** How many uses of fields with collections we remember. A collection is nearly always asked for something right after it was read from its field. */
	private static final int LATEST = 32;

	/** The mark of the area whose turns run, 0 if nobody is watched. The code that is woven in compares it with the marks of fields. */
	public static int now;

	/** The thread that has the turns: that of the server, or the one area thread. */
	private static volatile Thread runner;
	private static int round;
	/** The numbers that the areas of this round have in the engine. */
	private static final int[] NUMBERS = new int[AREAS + 1];
	private static int areas;

	/** The locks that the turn has. */
	private static Object[] held = new Object[16];
	private static int locks;
	/** What was only used with a lock in this round. */
	private static final Map<Place, Locked> LOCKED = new HashMap<>();

	/** The collections that were used in this round, found by their identity. Then their marks, and the fields they came from. */
	private static Object[] collections = new Object[1 << 10];
	private static int[] marks = new int[collections.length], fields = new int[collections.length];
	private static int known;

	private static final Object[] LATEST_VALUES = new Object[LATEST];
	private static final int[] LATEST_FIELDS = new int[LATEST];
	private static int reads;

	/** What {@link #now} was before a class started its static part, for every class that is in it. */
	private static final int[] BEFORE = new int[256];
	private static int starting;

	private Touch() {
	}

	/** One field of one object. A static field has no object. */
	record Place(Object object, int field) {
		@Override
		public boolean equals(Object other) {
			return other instanceof Place place && place.object == object && place.field == field;
		}

		@Override
		public int hashCode() {
			return System.identityHashCode(object) * 31 + field;
		}
	}

	private static final class Locked {
		private final int area;
		private boolean several, written;
		/** Those that all uses so far had in common. */
		private List<Object> locks;

		private Locked(int area, boolean written, List<Object> locks) {
			this.area = area;
			this.written = written;
			this.locks = locks;
		}
	}

	/** To be called by the server thread before areas run. What was used in earlier rounds counts no more. */
	public static void startRound() {
		round++;
		areas = 0;
		locks = 0;
		starting = 0;
		LOCKED.clear();
		Races.startRound();

		if (known > 0) {
			Arrays.fill(collections, null);
			known = 0;
		}
	}

	/** From now on the calling thread has turns of this area. */
	public static void enter(int number) {
		runner = Thread.currentThread();
		int area = 1;
		while (area <= areas && NUMBERS[area] != number) area++;

		if (area > areas) {
			if (area > AREAS) throw new IllegalStateException("more than " + AREAS + " areas");
			areas = area;
			NUMBERS[area] = number;
		}

		starting = 0;
		ThreadLocals.change(area);
		now = round << ROUND | area << AREA;
	}

	/** The turns are over, or a late call begins. Returns what {@link #resume} needs. */
	public static int leave() {
		int before = now;
		now = 0;
		if (before != 0) ThreadLocals.change(0);
		return before;
	}

	/** After a late call. */
	public static void resume(int before) {
		if (before == 0) return;

		ThreadLocals.change(before >> AREA & AREAS);
		now = before;
	}

	static int round() {
		return round;
	}

	/** Which area has left this mark, in the numbers of the engine. */
	static int areaOf(int mark) {
		return NUMBERS[mark >> AREA & AREAS];
	}

	static boolean isWrite(int mark) {
		return (mark & WRITTEN) != 0;
	}

	/** Called if the mark of a field does not say that this area has used it. Returns the new mark. */
	public static int read(int mark, Object object, int field) {
		return Thread.currentThread() == runner ? use(mark, object, field, 0) : mark;
	}

	/** Called if the mark of a field does not say that this area has changed it. Returns the new mark. */
	public static int write(int mark, Object object, int field) {
		return Thread.currentThread() == runner ? use(mark, object, field, WRITTEN) : mark;
	}

	private static int use(int mark, Object object, int field, int written) {
		int before = now, self = before & ~LOCK;
		boolean isFirst = mark >>> ROUND != self >>> ROUND;

		if (!Races.isWatched(field)) {
			if (isFirst && before == self) return self | written;
			if ((mark & ~FLAGS) == self) return mark | written;
		}

		now = 0; // what follows uses collections itself

		try {
			Races.remember(object, field, self | written);
			if (!isFirst) return useAgain(mark, object, field, self, written);
			if (before == self) return self | written;

			LOCKED.put(new Place(object, field), new Locked(self, written != 0, List.of(Arrays.copyOf(held, locks))));
			return round << ROUND | LOCK;
		} finally {
			now = before;
		}
	}

	private static int useAgain(int mark, Object object, int field, int self, int written) {
		if ((mark & ~FLAGS) == self) return mark | written;
		if ((mark & ~(FLAGS & ~LOCK)) == (round << ROUND | LOCK)) return useLocked(mark, object, field, self, written);
		if (written == 0 && (mark & WRITTEN) == 0) return round << ROUND;

		Races.found(object, field, self | written);
		return self | WRITTEN;
	}

	/** As long as all uses have one lock in common, they cannot happen at the same time. */
	private static int useLocked(int mark, Object object, int field, int self, int written) {
		Place place = new Place(object, field);
		Locked use = LOCKED.get(place);
		use.locks = use.locks.stream().filter(Touch::isHeld).toList();
		use.several |= use.area != self;
		boolean isRace = use.several && use.locks.isEmpty() && (use.written || written != 0);
		use.written |= written != 0;
		if (!use.locks.isEmpty()) return mark;

		LOCKED.remove(place);
		if (isRace) Races.found(object, field, self | written);
		return isRace ? self | WRITTEN : use.several ? round << ROUND : self | (use.written ? WRITTEN : 0);
	}

	private static boolean isHeld(Object lock) {
		for (int i = 0; i < locks; i++) {
			if (held[i] == lock) return true;
		}

		return false;
	}

	/** Called before a collection answers. */
	public static void readCollection(Object collection) {
		if (now == 0 || Thread.currentThread() != runner) return;

		int place = place(collection);
		if ((marks[place] & ~FLAGS) != now) marks[place] = use(marks[place], collection, fields[place], 0);
	}

	/** Called before a collection changes. */
	public static void writeCollection(Object collection) {
		if (now == 0 || Thread.currentThread() != runner) return;

		int place = place(collection);
		if (marks[place] != (now | WRITTEN)) marks[place] = use(marks[place], collection, fields[place], WRITTEN);
	}

	private static int place(Object collection) {
		int mask = collections.length - 1;
		int place = System.identityHashCode(collection) & mask;

		while (collections[place] != collection) {
			if (collections[place] == null) {
				if (known > mask >> 1) {
					makeRoom();
					return place(collection);
				}

				known++;
				collections[place] = collection;
				marks[place] = 0;
				fields[place] = fieldOf(collection);
				break;
			}

			place = place + 1 & mask;
		}

		return place;
	}

	private static void makeRoom() {
		Object[] oldCollections = collections;
		int[] oldMarks = marks, oldFields = fields;
		collections = new Object[oldCollections.length * 2];
		marks = new int[collections.length];
		fields = new int[collections.length];
		known = 0;

		for (int i = 0; i < oldCollections.length; i++) {
			if (oldCollections[i] == null) continue;

			int place = place(oldCollections[i]);
			marks[place] = oldMarks[i];
			fields[place] = oldFields[i];
		}
	}

	/**
	 * A collection is about to be written to a volatile field. Whoever finds it there also sees everything that was done to it
	 * before, so only what happens from now on counts.
	 */
	public static void publish(Object collection) {
		if (now != 0 && collection != null && Thread.currentThread() == runner) marks[place(collection)] = 0;
	}

	/** A collection was read from this field. It does not know that itself, but the report has to say it. */
	public static void remember(Object collection, int field) {
		if (now == 0 || Thread.currentThread() != runner) return;

		int place = reads++ & LATEST - 1;
		LATEST_VALUES[place] = collection;
		LATEST_FIELDS[place] = field;
	}

	private static int fieldOf(Object collection) {
		for (int i = 1; i <= LATEST; i++) {
			int place = reads - i & LATEST - 1;
			if (LATEST_VALUES[place] == collection) return LATEST_FIELDS[place];
		}

		return Races.UNKNOWN;
	}

	/** The turn has just got this lock. */
	public static void lock(Object lock) {
		if (now == 0 || Thread.currentThread() != runner) return;

		if (locks == held.length) held = Arrays.copyOf(held, locks * 2);
		held[locks++] = lock;
		now |= LOCK;
	}

	/** The turn is about to give this lock back. */
	public static void unlock(Object lock) {
		if (now == 0 || Thread.currentThread() != runner) return;

		for (int i = locks - 1; i >= 0; i--) {
			if (held[i] == lock) {
				System.arraycopy(held, i + 1, held, i, --locks - i);
				break;
			}
		}

		if (locks == 0) now &= ~LOCK;
	}

	/** After {@code tryLock}. */
	public static boolean lockIf(Object lock, boolean got) {
		if (got) lock(lock);
		return got;
	}

	/** The static part of a class begins. The JVM lets only one thread do this, and all others see what it has done. */
	public static void startClass() {
		if (Thread.currentThread() != runner || now == 0 && starting == 0) return;

		BEFORE[starting++] = now;
		now = 0;
	}

	public static void endClass() {
		if (Thread.currentThread() == runner && starting > 0) now = BEFORE[--starting];
	}
}
