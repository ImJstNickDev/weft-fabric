/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;
import java.util.function.IntUnaryOperator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * A small world: every area has some coins in a plain field. Ordinary turns move coins inside their own area, late calls move
 * them to another one. If a call ever ran beside a turn, coins would get lost or doubled sooner or later.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class RoundTest {
	private static final int COINS = 1_000_000;

	private static final class Area implements Round.Part {
		private final World world;
		private final int order;
		private final int turns;
		private int next;
		private int purse = COINS, chest;

		private Area(World world, int order, int turns) {
			this.world = world;
			this.order = order;
			this.turns = turns;
		}

		@Override
		public boolean turn() {
			if (next == turns || isNextAlone()) return false;

			assertTrue(world.isOpen, "a turn at rest");
			takeTurn();
			return true;
		}

		private boolean isNextAlone() {
			return world.alone.test(order * 1000 + next);
		}

		@Override
		public boolean isBlocked() {
			return next < turns;
		}

		private void takeTurn() {
			world.inTurn.incrementAndGet();
			world.steps.incrementAndGet();
			int number = next++;
			// take, wait a little, put: the way items get doubled if somebody else comes between
			int taken = purse;
			shake();
			purse = taken - 1;
			chest++;

			for (int i = 0; i < world.calls.applyAsInt(order * 1000 + number); i++) {
				Area other = world.areas.get((order + number + i) % world.areas.size());
				int answer = world.isOpen ? world.round.call(() -> world.inTheNameOf(this, other, number)) : world.inTheNameOf(this, other, number);
				assertEquals(number, answer);
				world.steps.incrementAndGet();
			}

			if (number == world.lookTurn && order % 2 == 0) {
				world.round.call(() -> {
					world.round.endHere();
					return null;
				});
				world.lookAround();
			}

			if (number == world.stillTurn && order % 2 == 0) {
				world.mayGoOn = world.goesOnAfterStill;
				world.round.standStill();
			}

			if (order == world.badArea && number == world.badTurn) throw new IllegalStateException("area " + order);

			world.steps.incrementAndGet();
			world.inTurn.decrementAndGet();
		}

		@Override
		public int order() {
			return order;
		}
	}

	private static final class World implements Round.Rest {
		private final List<Area> areas = new ArrayList<>();
		private final AtomicInteger inTurn = new AtomicInteger();
		/** Everybody counts here whenever he goes on. */
		private final AtomicInteger steps = new AtomicInteger();
		private final IntUnaryOperator calls;
		private IntPredicate alone = number -> false;
		private int hadAlone, stops;
		private int lastStop = -1;
		private Round round;
		private boolean isOpen;
		private volatile boolean mayGoOn = true;
		private int answered;
		private int badArea = -1, badTurn;
		private int stillTurn = -1, lookTurn = -1;
		private int looks;
		private boolean goesOnAfterStill;

		private World(int number, int turns, IntUnaryOperator calls) {
			this.calls = calls;
			for (int i = 0; i < number; i++) areas.add(new Area(this, i, turns + i % 3));
		}

		private int inTheNameOf(Area one, Area other, int number) {
			assertFalse(isOpen);
			int taken = other.purse;
			shake();
			other.purse = taken - 5;
			one.purse += 5;
			answered++;
			return number;
		}

		/** Reads what belongs to others. */
		private void lookAround() {
			int before = steps.get();

			for (int i = 0; i < 20; i++) {
				if (i % 5 == 0) Thread.yield();
				assertEquals(before, steps.get(), "somebody else goes on");
			}

			looks++;
		}

		@Override
		public void begin() {
			assertTrue(isOpen);
			isOpen = false;
		}

		@Override
		public boolean doAloneTurns(List<Round.Part> blocked) {
			assertFalse(isOpen);
			assertEquals(0, inTurn.get(), "somebody is in the middle of a turn");
			stops++;

			for (Round.Part part : blocked) {
				Area area = (Area) part;
				assertTrue(area.isNextAlone());

				while (area.isBlocked() && area.isNextAlone()) {
					area.takeTurn();
					hadAlone++;
				}
			}

			return stops != lastStop;
		}

		@Override
		public boolean end() {
			assertFalse(isOpen);
			isOpen = true;
			return mayGoOn;
		}

		private void run(int threads) {
			isOpen = true;
			round = new Round(areas.toArray(Area[]::new), threads, this);
			Thread[] helpers = new Thread[threads];

			for (int i = 0; i < threads; i++) {
				int number = i;
				helpers[i] = new AreaThread(() -> round.work(number));
				helpers[i].setDaemon(true);
				helpers[i].start();
			}

			try {
				round.serve();
			} finally {
				isOpen = false;
				for (Thread helper : helpers) join(helper);
			}
		}

		private void check(boolean complete) {
			long coins = 0;

			for (Area area : areas) {
				if (complete) assertEquals(area.turns, area.next, "turns of area " + area.order);
				assertEquals(area.next, area.chest);
				coins += area.purse + area.chest;
			}

			assertEquals((long) COINS * areas.size(), coins);
		}
	}

	private static void shake() {
		if (ThreadLocalRandom.current().nextInt(50) == 0) Thread.yield();
	}

	private static void join(Thread thread) {
		try {
			thread.join(10_000);
		} catch (InterruptedException e) {
			throw new AssertionError(e);
		}

		assertFalse(thread.isAlive(), "somebody waits for ever");
	}

	/** About one turn in {@code rare} asks once or twice. */
	private static IntUnaryOperator sometimes(int seed, int rare) {
		return number -> {
			int luck = new Random(seed * 31L + number).nextInt(rare);
			return luck == 0 ? 2 : luck == 1 ? 1 : 0;
		};
	}

	@Test
	void doesEveryTurnOnce() {
		for (int seed = 0; seed < 300; seed++) {
			World world = new World(seed % 7, 40, number -> 0);
			world.run(1 + seed % 4);
			world.check(true);
			assertFalse(world.round.isOver());
		}
	}

	@Test
	void nobodyRunsBesideALateCall() {
		int calls = 0;

		for (int seed = 0; seed < 1500; seed++) {
			World world = new World(2 + seed % 6, 60, sometimes(seed, 2 + seed % 30));
			world.run(1 + seed % 5);
			world.check(true);
			calls += world.answered;
		}

		assertTrue(calls > 10_000, "only " + calls + " calls");
	}

	@Test
	void turnsAloneHaveNobodyBesideThem() {
		int stops = 0;

		for (int seed = 0; seed < 1500; seed++) {
			World world = new World(1 + seed % 6, 60, sometimes(seed, 20));
			IntUnaryOperator luck = sometimes(seed + 1, 2 + seed % 20);
			world.alone = number -> luck.applyAsInt(number) > 0;
			world.run(1 + seed % 5);
			world.check(true);
			assertFalse(world.round.isOver());
			int expected = 0;

			for (Area area : world.areas) {
				for (int number = 0; number < area.turns; number++) expected += luck.applyAsInt(area.order * 1000 + number) > 0 ? 1 : 0;
			}

			assertEquals(expected, world.hadAlone);
			stops += world.stops;
		}

		assertTrue(stops > 10_000, "only " + stops + " stops");
	}

	@Test
	void endsIfTheTurnsAloneHaveChangedTooMuch() {
		for (int seed = 0; seed < 500; seed++) {
			World world = new World(4, 60, sometimes(seed, 30));
			world.alone = number -> number % 1000 == 10;
			world.lastStop = 1;
			world.run(1 + seed % 4);
			assertTrue(world.round.isOver());
			world.check(false);
			assertEquals(1, world.stops);
			assertEquals(0, world.inTurn.get(), "a turn was left in the middle");
		}
	}

	@Test
	void everybodyAsksAllTheTime() {
		for (int seed = 0; seed < 100; seed++) {
			World world = new World(5, 50, number -> 3);
			world.run(4);
			world.check(true);
			assertEquals((50 + 51 + 52 + 50 + 51) * 3, world.answered);
		}
	}

	@Test
	void endsAfterACallIfTheAreasMayNotGoOn() {
		for (int seed = 0; seed < 500; seed++) {
			World world = new World(4, 60, sometimes(seed, 20));
			world.mayGoOn = false;
			world.run(1 + seed % 4);
			assertTrue(world.round.isOver());
			world.check(false);
			assertEquals(0, world.inTurn.get(), "a turn was left in the middle");
			assertTrue(world.areas.stream().anyMatch(area -> area.next < area.turns));
		}
	}

	@Test
	void whoLooksAroundIsAloneUntilHisTurnIsOver() {
		for (int seed = 0; seed < 1000; seed++) {
			World world = new World(2 + seed % 5, 60, sometimes(seed, 5));
			world.lookTurn = seed % 20;
			world.run(1 + seed % 4);
			assertTrue(world.round.isOver());
			world.check(false);
			assertEquals(0, world.inTurn.get(), "a turn was left in the middle");
			assertTrue(world.looks > 0);
		}
	}

	@Test
	void twoWhoLookAroundAtOnceDoItOneAfterTheOther() throws Exception {
		for (int times = 0; times < 300; times++) {
			World world = new World(0, 0, number -> 0);
			world.isOpen = true;
			CyclicBarrier both = new CyclicBarrier(2);
			AtomicInteger looking = new AtomicInteger(), done = new AtomicInteger();
			Round.Part[] areas = new Round.Part[2];
			Arrays.setAll(areas, i -> new Once(() -> {
				meet(both); // so each of them is in the middle of its turn when the other one asks
				world.round.call(() -> {
					world.round.endHere();
					return null;
				});
				assertEquals(1, looking.incrementAndGet(), "the other one goes on");
				Thread.yield();
				looking.decrementAndGet();
				done.incrementAndGet();
			}));

			world.round = new Round(areas, 2, world);
			Thread[] helpers = {new AreaThread(() -> world.round.work(0)), new AreaThread(() -> world.round.work(1))};
			for (Thread helper : helpers) helper.start();
			world.round.serve();
			for (Thread helper : helpers) join(helper);
			assertEquals(2, done.get());
		}
	}

	private static void meet(CyclicBarrier others) {
		try {
			others.await();
		} catch (InterruptedException | BrokenBarrierException e) {
			throw new AssertionError(e);
		}
	}

	@Test
	void standsStillWhenSomebodySaysSo() {
		for (int seed = 0; seed < 400; seed++) {
			World world = new World(4, 60, sometimes(seed, 20));
			world.stillTurn = seed % 20;
			world.goesOnAfterStill = seed % 2 == 0;
			world.run(1 + seed % 4);
			assertEquals(!world.goesOnAfterStill, world.round.isOver());
			world.check(world.goesOnAfterStill);
			assertEquals(0, world.inTurn.get(), "a turn was left in the middle");
		}
	}

	@Test
	void throwsWhatTheFirstAreaHasThrown() {
		for (int seed = 0; seed < 500; seed++) {
			World world = new World(4, 30, sometimes(seed, 10));
			world.badArea = seed % 4;
			world.badTurn = seed % 30;
			IllegalStateException problem = assertThrows(IllegalStateException.class, () -> world.run(3));
			assertEquals("area " + world.badArea, problem.getMessage());
			world.check(false);
			assertEquals(1, world.inTurn.get(), "only the bad turn is left in the middle");
		}
	}

	/** An area with one turn. */
	private static final class Once implements Round.Part {
		private final Runnable turn;
		private boolean isDone;

		private Once(Runnable turn) {
			this.turn = turn;
		}

		@Override
		public boolean turn() {
			if (isDone) return false;
			isDone = true;
			turn.run();
			return true;
		}

		@Override
		public int order() {
			return 0;
		}
	}

	@Test
	void theCallerGetsTheExceptionOfHisCall() {
		IllegalStateException problem = new IllegalStateException("on purpose");
		List<Throwable> caught = new ArrayList<>();
		World world = new World(0, 0, number -> 0);
		world.isOpen = true;
		Once area = new Once(() -> caught.add(assertThrows(IllegalStateException.class, () -> world.round.call(() -> {
			throw problem;
		}))));
		world.round = new Round(new Round.Part[] {area}, 1, world);
		Thread helper = new AreaThread(() -> world.round.work(0));
		helper.start();
		world.round.serve();
		join(helper);
		assertSame(problem, caught.get(0));
	}

	@Test
	void theServerThreadCanDoItAlone() {
		for (int seed = 0; seed < 50; seed++) {
			for (int form = 0; form < 2; form++) {
				World world = new World(5, 40, sometimes(seed, 8));
				world.isOpen = true;
				world.round = new Round(world.areas.toArray(Area[]::new), 0, world);

				if (form == 0) {
					world.round.runHere();
				} else {
					world.round.runHere(new Random(seed), 6);
				}

				world.check(true);
			}
		}
	}

	@Test
	void aloneItEndsAfterTheTurnWithTheCall() {
		World world = new World(3, 40, number -> number == 1005 ? 2 : 0);
		world.isOpen = true;
		world.mayGoOn = false;
		world.round = new Round(world.areas.toArray(Area[]::new), 0, world);
		world.round.runHere();
		assertTrue(world.round.isOver());
		assertEquals(List.of(40, 6, 0), world.areas.stream().map(area -> area.next).toList());
		assertEquals(0, world.inTurn.get());
		world.check(false);
	}

	@Test
	void aloneItEndsAfterTheTurnThatLooksAround() {
		World world = new World(3, 40, number -> 0);
		world.isOpen = true;
		world.lookTurn = 7;
		world.round = new Round(world.areas.toArray(Area[]::new), 0, world);
		world.round.runHere();
		assertTrue(world.round.isOver());
		assertEquals(List.of(8, 0, 0), world.areas.stream().map(area -> area.next).toList());
	}

	@Test
	void aloneItStandsStillAfterTheTurnThatSaysSo() {
		World world = new World(3, 40, number -> 0);
		world.isOpen = true;
		world.stillTurn = 7;
		world.round = new Round(world.areas.toArray(Area[]::new), 0, world);
		world.round.runHere();
		assertTrue(world.round.isOver());
		assertEquals(List.of(8, 0, 0), world.areas.stream().map(area -> area.next).toList());
	}
}
