/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import org.jetbrains.annotations.Nullable;

/**
 * One loop of a level, shared between its areas. Every member has exactly one turn, and inside an area the turns come in the
 * order of the loop.
 *
 * <p>A turn that might reach something outside of its area is done by the server thread while all areas stand. An area that
 * begins with such turns has them before the others start. Later ones come as soon as a thread has nothing else to do.
 *
 * <p>So how far the other areas are in that moment depends on how fast the threads were. A turn that reaches into other areas
 * therefore waits until none of them can go on. So any number of threads ends in the same world, as long as no land comes or
 * goes in the middle of the loop.
 */
final class Fork<T> implements Round.Rest {
	/** When a turn may come. */
	enum When {
		/** While other areas run. */
		BESIDE,
		/** As soon as all stand. No other area notices how early that is. */
		ALONE,
		/** When no other area can go on. In the game, too, what came last into the world is the last in the loop. */
		LAST
	}

	/** The loop of the game. */
	interface Loop<T> {
		/** The area on whose land the member stands, null if there is none. */
		@Nullable Area areaOf(T member);

		/** Whether nobody has read the code of this turn. Then its whole area runs alone. */
		boolean isUnknown(T member);

		/** The question before the turn. Asked by the thread that would do the turn, while other areas may run. */
		When ask(T member, Area area);

		void turn(T member);

		/** How long the turns of this area took the last time, 0 if nobody knows. */
		default long nanosOf(Area area) {
			return 0;
		}

		default void setNanosOf(Area area, long nanos) { }
	}

	/** The level around the loop. */
	interface Ground {
		Land land();

		/** All stand: searches the areas again if land came or went. */
		void searchAreas();

		/** The thread that calls this works for the area until {@link #leave}. */
		void enter(Area area);

		void leave();

		/** The round that is about to start, for late calls. Null when it is over. */
		void open(@Nullable Round round);

		/** From now on areas run: they write down what they want to change in the tables of the level. */
		void freeze();

		/** All stand: makes these changes, in the order of the areas. Can be said twice, and never throws. */
		void rest();

		/** Somebody had a second turn or none: an entity or a chunk was in two areas. */
		void report(String fault);

		/** Whether something went wrong, so that everything has to go on with one thread. */
		boolean isStopped();
	}

	/** Who runs the areas of a round. It makes no difference for the game. */
	interface Form {
		/** How many threads help with so many areas. None: the server thread does everything itself. */
		int threads(int areas);

		void run(Round round);

		/**
		 * Whether an area that stands before a turn alone makes room for another one. If not, the round is over when all are done or
		 * stand, so which turns run together depends only on the game and never on how fast something was. That is for tests.
		 */
		default boolean makesRoom() {
			return true;
		}

		/** Into how many pieces to cut a loop that only reads, see {@link Slices}. For less than {@code fewest} it is not worth it. */
		default int pieces(int size, int fewest) {
			return 1;
		}

		/** The fork is over. */
		default void close() { }
	}

	/** With fewer members the server thread has found their areas before the others are awake. */
	private static final int FEWEST = 2000;
	/** What a turn takes if nobody knows better. */
	private static final long USUAL_NANOS = 2000;
	/** An area whose mobs search ways in every fourth tick should not change its place in the queue all the time. */
	private static final int MEMORY = 4;

	private final Ground ground;
	private final Loop<T> loop;
	private final Form form;
	private final List<T> members;
	private final boolean[] hadTurn;
	/**
	 * Whether a turn has reached into other areas. It may have carried somebody there, and a turn over there carries him on to where
	 * no land is, before or after we ask for him. So from then on both is the same for us.
	 */
	private boolean hasReachedOut;
	private @Nullable Round round;
	/** For the report. */
	int rounds, stops, aloneTurns;

	/** Only on the server thread and at rest. The members are in the order of the game. */
	Fork(Ground ground, Form form, Loop<T> loop, List<T> members) {
		this.ground = ground;
		this.form = form;
		this.loop = loop;
		this.members = members;
		hadTurn = new boolean[members.size()];
	}

	void run() {
		try {
			runAll();
		} finally {
			form.close();
		}

		for (int index = 0; index < hadTurn.length; index++) {
			if (!hadTurn[index]) {
				ground.report("somebody was forgotten in a loop");
				takeTurn(index);
			}
		}
	}

	private void runAll() {
		List<Part> parts = cut();

		while (!parts.isEmpty()) {
			runAlone(parts);

			if (!ground.isStopped() && !ground.land().hasChanged()) {
				parts.removeIf(Part::isDone);
				if (!parts.isEmpty()) runTogether(parts);
			}

			if (ground.isStopped()) {
				runRest();
				return;
			}

			if (ground.land().hasChanged()) parts = cut();
		}
	}

	/** All stand, and nobody has to come back to his area. */
	private void runAlone(List<Part> parts) {
		boolean canOneGoOn = false;
		for (Part part : parts) canOneGoOn |= part.doAloneTurns(When.ALONE);
		if (canOneGoOn || ground.land().hasChanged()) return;

		for (Part part : parts) part.doAloneTurns(When.LAST);
	}

	/** Gives each member that had no turn yet to the area on whose land it stands. In the order of the areas. */
	private List<Part> cut() {
		ground.searchAreas();
		List<Part> parts = new ArrayList<>();
		parts.add(new Part(null)); // for those without land
		for (Area area : ground.land().areas()) parts.add(new Part(area));

		int[] places = new int[hadTurn.length];
		boolean[] isUnknown = new boolean[hadTurn.length];
		Slices.run(hadTurn.length, form.pieces(hadTurn.length, FEWEST), (slice, from, to) -> findPlaces(from, to, places, isUnknown));

		for (int index = 0; index < hadTurn.length; index++) {
			if (!hadTurn[index]) parts.get(places[index]).add(index, isUnknown[index]);
		}

		parts.removeIf(Part::isDone);
		return parts;
	}

	/** Which of the parts each member belongs to. */
	private void findPlaces(int from, int to, int[] places, boolean[] isUnknown) {
		for (int index = from; index < to; index++) {
			if (hadTurn[index]) continue;

			T member = members.get(index);
			Area area = loop.areaOf(member);
			places[index] = area == null ? 0 : area.number + 1;
			isUnknown[index] = loop.isUnknown(member);
		}
	}

	private void runTogether(List<Part> parts) {
		List<Part> queue = parts;
		int threads = form.threads(parts.size());

		if (threads > 1) { // whoever takes longest begins, so that nobody waits for him at the end
			queue = new ArrayList<>(parts);
			queue.sort(Comparator.comparingLong(Part::nanosLeft).reversed());
		}

		round = new Round(queue.toArray(Round.Part[]::new), threads, this);
		rounds++;
		ground.open(round);
		ground.freeze();

		try {
			form.run(round);
		} finally {
			ground.open(null);
			ground.rest();
		}
	}

	/** What the turns of an area took in this fork. */
	void setNanosOf(Area area, long nanos) {
		long before = loop.nanosOf(area);
		loop.setNanosOf(area, before == 0 ? nanos : before + (nanos - before) / MEMORY);
	}

	@Override
	public void begin() {
		ground.rest();
	}

	/** For these turns it is as if the round was over. If the land has changed, it is, because the areas have to be cut again. */
	@Override
	public boolean doAloneTurns(List<Round.Part> blocked) {
		if (ground.land().hasChanged()) return false;

		stops++;
		ground.open(null);

		try {
			for (Round.Part part : blocked) ((Fork<?>.Part) part).doAloneTurns(When.ALONE);
		} finally {
			ground.open(round);
		}

		return !ground.land().hasChanged();
	}

	@Override
	public boolean end() {
		ground.freeze();
		return !ground.isStopped() && !ground.land().isJoined();
	}

	/** Without areas, in the order of the game. */
	private void runRest() {
		for (int index = 0; index < hadTurn.length; index++) {
			if (!hadTurn[index]) takeTurn(index);
		}
	}

	private void takeTurn(int index) {
		if (hadTurn[index]) {
			ground.report("somebody was about to have a second turn in a loop");
			return;
		}

		hadTurn[index] = true;
		loop.turn(members.get(index));
	}

	/** What one area has to do in this loop. */
	private final class Part implements Round.Part {
		private final @Nullable Area area;
		private int[] indexes = new int[16];
		private int size;
		private int next;
		/** Everything in here runs alone. */
		private boolean isSolo;
		/** For the next turn. Only {@code BESIDE} is asked again: until the turn really starts, others may change that. */
		private When answer = When.BESIDE;

		private Part(@Nullable Area area) {
			this.area = area;
			isSolo = area == null;
		}

		private void add(int index, boolean isUnknown) {
			if (size == indexes.length) indexes = Arrays.copyOf(indexes, size * 2);
			indexes[size++] = index;
			isSolo |= isUnknown;
		}

		private boolean isDone() {
			return next == size;
		}

		/** If it goes as the last time. */
		private long nanosLeft() {
			long nanos = loop.nanosOf(area);
			return nanos == 0 ? (size - next) * USUAL_NANOS : nanos * (size - next) / size;
		}

		@Override
		public boolean isBlocked() {
			return !isDone() && answer == When.ALONE && form.makesRoom();
		}

		private When ask() {
			if (answer == When.BESIDE) {
				T member = members.get(indexes[next]);
				Area there = loop.areaOf(member);

				if (there == null) {
					answer = hasReachedOut ? When.LAST : When.ALONE; // nobody lives there
				} else {
					answer = isSolo || there != area ? When.LAST : loop.ask(member, area);
				}
			}

			return answer;
		}

		/** On the server thread and at rest. Returns whether the next turn may run beside other areas. */
		private boolean doAloneTurns(When latest) {
			if (isDone()) return false;
			enter();

			try {
				while (!isDone() && ask() != When.BESIDE && answer.compareTo(latest) <= 0 && !ground.isStopped()) {
					aloneTurns++;
					hasReachedOut |= answer == When.LAST;
					takeNext();
				}
			} finally {
				leave();
			}

			return !isDone() && answer == When.BESIDE;
		}

		private void takeNext() {
			answer = When.BESIDE;
			takeTurn(indexes[next++]);
		}

		@Override
		public void enter() {
			if (area != null) ground.enter(area);
		}

		@Override
		public boolean turn() {
			if (isDone() || ask() != When.BESIDE) return false;

			takeNext();
			return true;
		}

		@Override
		public void leave() {
			if (area != null) ground.leave();
		}

		@Override
		public int order() {
			return area.number;
		}
	}
}
