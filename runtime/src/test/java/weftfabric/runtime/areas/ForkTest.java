/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.LockSupport;
import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/**
 * A small world of mobs in a few villages far from each other. They walk, push each other, take coins from the chest of their
 * village, load chunks, and sometimes travel to another village or rob it. The order of the turns decides what everybody gets,
 * and a turn in the wrong moment loses or doubles coins.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ForkTest {
	/** In chunks. */
	private static final int DISTANCE = 64, WIDTH = 8;
	private static final int SEEDS = 40;
	private static final AreaThreads THREADS = new AreaThreads();
	/** What ended an area thread. Nothing may ever do that. */
	private static final Queue<Throwable> deaths = new ConcurrentLinkedQueue<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Thread.setDefaultUncaughtExceptionHandler((thread, e) -> deaths.add(e));
	}

	@AfterAll
	static void stopWatching() {
		Thread.setDefaultUncaughtExceptionHandler(null);
	}

	@AfterEach
	void everyThreadLives() {
		assertEquals(List.of(), List.copyOf(deaths));
	}

	private record Shuffled(Random luck, int mostTurns) implements Fork.Form {
		@Override
		public int threads(int areas) {
			return 0;
		}

		@Override
		public void run(Round round) {
			round.runHere(luck, mostTurns);
		}
	}

	private record Threads(int most, boolean makesRoom) implements Fork.Form {
		private Threads(int most) {
			this(most, true);
		}

		@Override
		public int threads(int areas) {
			return THREADS.wake(Math.min(most, areas));
		}

		@Override
		public void run(Round round) {
			THREADS.run(round);
		}

		@Override
		public void close() {
			THREADS.sleep();
		}
	}

	private static final class Village {
		private final int number;
		private long chest = 1_000_000;
		/** Changes with everything that happens here, and with its order. */
		private long history;
		private int landWidth = WIDTH;
		private final List<Mob> mobs = new ArrayList<>();

		private Village(int number) {
			this.number = number;
		}
	}

	private static final class Mob {
		private final int id;
		private Village village;
		/** In chunks. */
		private int x, z;
		private long purse;
		/** The first two need a turn alone. A shy one stays at home. */
		private boolean wantsToTravel, isShy, isGone;
		private int turns;

		private Mob(int id) {
			this.id = id;
		}
	}

	private static final class World implements Fork.Ground, Fork.Loop<Mob> {
		private final Land land = new Land();
		private final List<Village> villages = new ArrayList<>();
		private final List<Mob> mobs = new ArrayList<>();
		private final ThreadLocal<Area> here = new ThreadLocal<>();
		private final Map<Integer, Notes> notes = new HashMap<>();
		/** A table of the level. */
		private final Map<Integer, List<Integer>> table = new HashMap<>();
		private final Random luck;
		private final boolean isPeaceful;
		private boolean isLandFixed;
		private @Nullable Round round;
		private boolean isFrozen;
		private boolean isStopped;
		private long draw;
		private int tick, rounds, aloneTurns, lateCalls, grown, visits;
		private final Queue<String> faults = new ConcurrentLinkedQueue<>();
		private int stopAtCall = -1;
		private int unknownId = -1, badId = -1;

		private World(int seed, boolean isPeaceful) {
			luck = new Random(seed);
			this.isPeaceful = isPeaceful;
			int count = 2 + luck.nextInt(5);

			for (int i = 0; i < count; i++) {
				Village village = new Village(i);
				villages.add(village);
				for (int x = 0; x < WIDTH; x++) join(village, x);
			}

			for (int id = 0; id < 30 * count; id++) {
				Mob mob = new Mob(id);
				mob.purse = 100;
				mobs.add(mob);
				settle(mob, villages.get(luck.nextInt(count)), luck.nextInt(WIDTH));
			}
		}

		private Cell join(Village village, int x) {
			return land.join(village.number * DISTANCE + x, 0, null);
		}

		private static void settle(Mob mob, Village village, int x) {
			if (mob.village != null) mob.village.mobs.remove(mob);
			mob.village = village;
			village.mobs.add(mob);
			mob.x = village.number * DISTANCE + x;
		}

		@Override
		public Land land() {
			return land;
		}

		@Override
		public void enter(Area area) {
			assertTrue(here.get() == null);
			here.set(area);
		}

		@Override
		public void leave() {
			assertNotNull(here.get());
			here.remove();
		}

		@Override
		public void open(@Nullable Round newRound) {
			round = newRound;
		}

		@Override
		public void searchAreas() {
			assertFalse(isFrozen);
			land.refresh();
			for (Area area : land.areas()) notes.computeIfAbsent(area.number, number -> new Notes());
		}

		@Override
		public void freeze() {
			assertFalse(isFrozen);
			isFrozen = true;
		}

		@Override
		public void rest() {
			isFrozen = false;
			Notes.makeAll(land.areas().stream().map(area -> notes.get(area.number)).toList());
		}

		@Override
		public void report(String fault) {
			faults.add(fault);
			isStopped = true;
			if (round != null) round.standStill();
		}

		@Override
		public boolean isStopped() {
			return isStopped;
		}

		@Override
		public @Nullable Area areaOf(Mob mob) {
			Cell cell = land.cellAt(mob.x, mob.z);
			return cell == null ? null : cell.area;
		}

		@Override
		public boolean isUnknown(Mob mob) {
			return mob.id == unknownId;
		}

		@Override
		public Fork.When ask(Mob mob, Area area) {
			if (isFrozen) assertSame(area, here.get());
			if (mob.wantsToTravel) return Fork.When.LAST;
			return mob.isShy ? Fork.When.ALONE : Fork.When.BESIDE;
		}

		@Override
		public void turn(Mob mob) {
			mob.turns++;
			if (mob.id == badId) throw new IllegalStateException("mob " + mob.id);
			if (mob.isGone || !isThere(mob)) return; // the game passes over them too

			if (isFrozen) assertSame(areaOf(mob), here.get(), "a turn on foreign land");
			if (mob.id == unknownId) assertFalse(isFrozen);

			Random turnLuck = new Random(draw + mob.id * 7919L);
			Village village = mob.village;
			village.history = village.history * 31 + mob.id;
			village.history = village.history * 31 + move(village, mob, turnLuck.nextInt(40));
			Mob other = village.mobs.get(turnLuck.nextInt(village.mobs.size()));
			if (!isThere(other)) other = mob;

			if (mob.wantsToTravel) {
				assertFalse(isFrozen);
				mob.wantsToTravel = false;
				visit(mob, turnLuck);
				return;
			}

			if (mob.isShy) assertFalse(isFrozen);

			switch (turnLuck.nextInt(12)) {
			case 0 -> mob.x = village.number * DISTANCE + turnLuck.nextInt(village.landWidth);
			case 1 -> other.x = village.number * DISTANCE + turnLuck.nextInt(village.landWidth);
			case 2 -> other.x = village.number * DISTANCE + 40; // no land there
			case 3 -> other.isGone = other != mob;
			case 4 -> write(village, mob);
			case 5 -> call(() -> grow(village));
			case 6 -> village.history += call(() -> pay(mob));
			default -> { }
			}

			int wish = isPeaceful ? 4 : turnLuck.nextInt(25);
			mob.wantsToTravel = wish == 0;
			mob.isShy = wish == 1 || wish == 2;
		}

		/** Nobody finds a mob in a chunk that is not loaded. */
		private boolean isThere(Mob mob) {
			return land.cellAt(mob.x, mob.z) != null;
		}

		/** From the chest to a mob, the way a hopper moves an item. */
		private long move(Village village, Mob mob, int coins) {
			long found = village.chest;
			int delay = ThreadLocalRandom.current().nextInt(400);

			if (delay < 2) {
				Thread.yield();
			} else if (delay == 2) {
				LockSupport.parkNanos(20_000);
			}

			village.chest = found - coins;
			mob.purse += coins;
			return found;
		}

		private void visit(Mob mob, Random turnLuck) {
			if (isPeaceful) { // then nobody else travels
				for (Mob other : mobs) assertTrue(other.turns == tick || other.village == mob.village, "mob " + other.id + " still has to have its turn");
				visits++;
			}

			Village other = villages.get(turnLuck.nextInt(villages.size()));
			move(other, mob, 500);
			other.history = other.history * 31 + mob.id;
			Mob traveller = turnLuck.nextBoolean() ? mob : other.mobs.get(turnLuck.nextInt(other.mobs.size()));
			if (isThere(traveller)) settle(traveller, traveller == mob ? other : mob.village, 0);
		}

		private void write(Village village, Mob mob) {
			if (isFrozen) {
				notes.get(here.get().number).add(() -> write(village, mob));
			} else {
				table.computeIfAbsent(village.number, number -> new ArrayList<>()).add(mob.id);
			}
		}

		private <T> T call(Supplier<T> work) {
			if (!isFrozen) return work.get();

			Area area = here.get();
			return round.call(() -> {
				assertFalse(isFrozen);
				Area before = here.get();
				here.set(area);

				try {
					if (++lateCalls == stopAtCall) isStopped = true;
					return work.get();
				} finally {
					if (before == null) {
						here.remove();
					} else {
						here.set(before);
					}
				}
			});
		}

		private int grow(Village village) {
			if (isLandFixed || village.landWidth > DISTANCE / 4) return 0;

			grown++;
			Cell cell = join(village, village.landWidth++);
			if (cell.area == null) cell.area = here.get();
			return 1;
		}

		private long pay(Mob mob) {
			mob.purse -= 3;
			mob.village.chest += 3;
			return mob.purse;
		}

		private void run(Fork.Form form) {
			tick++;
			draw = luck.nextLong();
			Fork<Mob> fork = new Fork<>(this, form, this, List.copyOf(mobs));
			fork.run();
			rounds += fork.rounds;
			aloneTurns += fork.aloneTurns;
			assertFalse(isFrozen);
			assertTrue(here.get() == null);
		}

		/** The same as in a level that is not divided. */
		private void runLikeTheGame() {
			tick++;
			draw = luck.nextLong();
			mobs.forEach(this::turn);
		}

		private void check() {
			assertEquals(List.of(), List.copyOf(faults));
			long coins = 0;
			for (Village village : villages) coins += village.chest;

			for (Mob mob : mobs) {
				assertEquals(tick, mob.turns, "turns of mob " + mob.id);
				coins += mob.purse;
			}

			assertEquals(villages.size() * 1_000_000L + mobs.size() * 100L, coins);
		}

		private String state() {
			StringBuilder ret = new StringBuilder();
			for (Village village : villages) ret.append(village.number).append(' ').append(village.chest).append(' ').append(village.history).append(' ').append(village.landWidth).append(' ').append(table.get(village.number)).append('\n');
			for (Mob mob : mobs) ret.append(mob.id).append(' ').append(mob.village.number).append(' ').append(mob.x).append(' ').append(mob.purse).append(' ').append(mob.isGone).append('\n');
			return ret.toString();
		}
	}

	private static List<Fork.Form> forms(int seed) {
		return List.of(new Shuffled(new Random(seed), 1), new Shuffled(new Random(seed), 7), new Threads(1), new Threads(2 + seed % 3), new Threads(2 + seed % 3, false));
	}

	@Test
	void everyFormEndsInTheSameWorld() {
		int rounds = 0, aloneTurns = 0, lateCalls = 0, grown = 0;

		for (int seed = 0; seed < 2 * SEEDS; seed++) {
			boolean isLandFixed = seed % 2 == 0;
			World expected = new World(seed, false);
			expected.isLandFixed = isLandFixed;

			for (int tick = 0; tick < 12; tick++) expected.run(AreaForm.ONE);
			expected.check();
			rounds += expected.rounds;
			aloneTurns += expected.aloneTurns;
			lateCalls += expected.lateCalls;
			grown += expected.grown;

			for (Fork.Form form : forms(seed)) {
				World world = new World(seed, false);
				world.isLandFixed = isLandFixed;
				for (int tick = 0; tick < 12; tick++) world.run(form);
				world.check();
				// New land divides the rest of the loop again, and how much is left by then depends on the threads.
				if (!isLandFixed && form instanceof Threads threads && threads.most > 1 && threads.makesRoom) continue;
				assertEquals(expected.state(), world.state(), "seed " + seed + ", " + form);
				assertEquals(expected.aloneTurns, world.aloneTurns);
			}
		}

		assertTrue(rounds > 2 * 12 * SEEDS && aloneTurns > 100 * SEEDS && lateCalls > 100 * SEEDS && grown > 10 * SEEDS, rounds + " rounds, " + aloneTurns + " turns alone, " + lateCalls + " late calls, " + grown + " chunks");
	}

	@Test
	void whoTravelsFindsEverybodyThereAfterTheirTurns() {
		for (int seed = 0; seed < SEEDS; seed++) {
			for (Fork.Form form : List.of(AreaForm.ONE, new Threads(1), new Threads(3), new Threads(3, false))) {
				World world = new World(seed, true);
				world.mobs.get(seed % world.mobs.size()).wantsToTravel = true;
				world.run(form);
				world.check();
				assertEquals(1, world.visits);
			}
		}
	}

	/** Those to whom somebody was carried may carry him on, before or after we ask. That may not decide when his turn comes. */
	@Test
	void whoWasCarriedAwayComesLast() {
		for (int seed = 0; seed < SEEDS; seed++) {
			World world = new World(seed, true);
			List<Mob> mobs = world.mobs.subList(0, 6);
			for (Mob mob : mobs) World.settle(mob, world.villages.get(mob.id % 2), 0);
			Mob guest = mobs.get(5);
			List<Integer> order = new ArrayList<>();

			new Fork<>(world, new Shuffled(new Random(seed), 1), new Fork.Loop<Mob>() {
				@Override
				public @Nullable Area areaOf(Mob mob) {
					return world.areaOf(mob);
				}

				@Override
				public boolean isUnknown(Mob mob) {
					return false;
				}

				@Override
				public Fork.When ask(Mob mob, Area area) {
					return mob.id == 0 || mob.id == 1 || mob.id == 4 ? Fork.When.LAST : Fork.When.BESIDE;
				}

				@Override
				public void turn(Mob mob) {
					order.add(mob.id);
					if (mob.id == 1) World.settle(guest, world.villages.get(0), 0);
					if (mob.id == 2) guest.x += 40; // no land there
				}
			}, mobs).run();

			assertEquals(List.of(0, 1, 4, 5), order.stream().filter(id -> id != 2 && id != 3).toList(), () -> "order " + order);
		}
	}

	@Test
	void villagesWithNothingInCommonGetTheTickOfTheGame() {
		for (int seed = 0; seed < SEEDS; seed++) {
			World expected = new World(seed, true);
			for (int tick = 0; tick < 12; tick++) expected.runLikeTheGame();
			expected.check();
			List<Fork.Form> forms = new ArrayList<>(forms(seed));
			forms.add(AreaForm.ONE);

			for (Fork.Form form : forms) {
				World world = new World(seed, true);
				for (int tick = 0; tick < 12; tick++) world.run(form);
				world.check();
				assertEquals(expected.state(), world.state(), "seed " + seed + ", " + form);
			}
		}
	}

	@Test
	void nobodyLosesHisTurnWhenTheAreasHaveToStop() {
		for (int seed = 0; seed < 2 * SEEDS; seed++) {
			for (Fork.Form form : List.of(AreaForm.ONE, new Shuffled(new Random(seed), 4), new Threads(1), new Threads(3))) {
				World world = new World(seed, false);
				world.stopAtCall = 1 + seed % 20;
				for (int tick = 0; tick < 4; tick++) world.run(form);
				world.check();
				assertTrue(world.isStopped);
			}
		}
	}

	@Test
	void anUnknownMobTurnsItsWholeAreaIntoTurnsAlone() {
		for (int seed = 0; seed < SEEDS; seed++) {
			World world = new World(seed, true);
			world.unknownId = seed % world.mobs.size();
			Village village = world.mobs.get(world.unknownId).village;
			int mobs = village.mobs.size();
			world.run(new Threads(3));
			world.check();
			assertTrue(world.aloneTurns >= mobs);
		}
	}

	@Test
	void anExceptionOfATurnEndsTheLoop() {
		for (int seed = 0; seed < SEEDS; seed++) {
			for (Fork.Form form : List.of(AreaForm.ONE, new Threads(3))) {
				World world = new World(seed, false);
				world.badId = seed % world.mobs.size();
				IllegalStateException problem = assertThrows(IllegalStateException.class, () -> world.run(form));
				assertEquals("mob " + world.badId, problem.getMessage());
				assertFalse(world.isFrozen);
				assertTrue(world.round == null);
				for (Notes notes : world.notes.values()) assertTrue(notes.isEmpty());
			}
		}
	}

	@Test
	void threadsSleepBetweenTwoForks() throws InterruptedException {
		new World(1, true).run(new Threads(3));
		List<Thread> threads = Thread.getAllStackTraces().keySet().stream().filter(thread -> thread.getName().startsWith("weft-fabric area thread")).toList();
		assertFalse(threads.isEmpty());

		for (Thread thread : threads) {
			while (thread.getState() != Thread.State.WAITING) Thread.sleep(1); // or the test takes too long
		}
	}
}
