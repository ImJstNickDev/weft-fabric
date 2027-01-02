/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;

import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;

/** Two areas, and in the middle of a turn something happens that must not. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class FaultsTest {
	/** In chunks. */
	private static final int FAR = 64;
	private static final int MEMBERS = 40;

	@TempDir
	private Path server;
	private Path file;
	private final Land land = new Land();
	private final LevelGround ground = new LevelGround(null, land);
	private final int[] turns = new int[MEMBERS];
	private final Thread[] threads = new Thread[MEMBERS];
	/** Those whose turn came after the areas had stopped. */
	private final List<Integer> afterwards = new ArrayList<>();
	private Fork<Integer> fork;
	private RunCounts counts;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void makeLand() {
		file = server.resolve("config/areas-stopped.txt");
		Guard.start(file);
		land.join(0, 0, null);
		land.join(FAR, 0, null);
	}

	/** Other tests let areas run. */
	@AfterEach
	void forget() throws IOException {
		Files.deleteIfExists(file);
		Guard.start(file);
	}

	/** Every second member lives in the second area. */
	private static int chunkOf(int member) {
		return member % 2 * FAR;
	}

	private static BlockPos homeOf(int member) {
		return new BlockPos(chunkOf(member) * 16 + 8, 64, 8);
	}

	/** Everybody has to get exactly one turn, whatever happens in it. */
	private void run(AreaForm form, Consumer<Integer> turn) {
		prepare(form, turn);
		fork.run();
		for (int member = 0; member < MEMBERS; member++) assertEquals(1, turns[member], "turns of " + member);
		finish();
	}

	private void finish() {
		assertNull(Here.get());
		assertTrue(ground.round() == null && !ground.isFrozen());
		counts = ground.endFork(fork);
	}

	private void prepare(AreaForm form, Consumer<Integer> turn) {
		Here.startGame(); // each test has a thread of its own
		ground.searchAreas();
		Arrays.fill(turns, 0);

		fork = new Fork<>(ground, form, new Fork.Loop<Integer>() {
			@Override
			public @Nullable Area areaOf(Integer member) {
				return land.cellAt(chunkOf(member), 0).area;
			}

			@Override
			public boolean isUnknown(Integer member) {
				return false;
			}

			@Override
			public Fork.When ask(Integer member, Area area) {
				return Fork.When.BESIDE;
			}

			@Override
			public void turn(Integer member) {
				turns[member]++;
				threads[member] = Thread.currentThread();

				if (Here.get() == null) {
					afterwards.add(member);
				} else {
					turn.accept(member);
				}
			}
		}, IntStream.range(0, MEMBERS).boxed().toList());
	}

	/** Who had his turn, as the fork knows it. */
	private boolean[] hadTurn() {
		try {
			Field field = Fork.class.getDeclaredField("hadTurn");
			field.setAccessible(true);
			return (boolean[]) field.get(fork);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private void assertStopped(int surprises, int damages, String... words) throws IOException {
		assertEquals(surprises, Guard.surprises(), "faults A");
		assertEquals(damages, Guard.damages(), "faults B");
		assertEquals(damages > 0, Guard.mayBeDamaged());
		assertEquals(surprises + damages > 0, Guard.isStopped());
		assertEquals(surprises + damages > 0, Files.exists(file));
		String text = Files.exists(file) ? Files.readString(file) : "";
		for (String word : words) assertTrue(text.contains(word), word + " in " + text);

		if (surprises + damages > 0) {
			assertEquals(1, fork.rounds);
			assertFalse(afterwards.isEmpty(), "the rest has one thread");
			assertEquals(afterwards.stream().sorted().toList(), afterwards, "in the order of the level");
			for (int member : afterwards) assertSame(Thread.currentThread(), threads[member]);
		} else {
			assertEquals(List.of(), afterwards);
		}
	}

	/** Lets two turns be in the middle at the same time. */
	private static void meet(CyclicBarrier barrier) {
		try {
			barrier.await();
		} catch (InterruptedException | BrokenBarrierException e) {
			throw new IllegalStateException(e);
		}
	}

	@ParameterizedTest
	@EnumSource
	void aWriteOnForeignLandIsADamage(AreaForm form) throws IOException {
		boolean[] isOver = new boolean[1];

		run(form, member -> {
			if (member == 6) {
				Nets.touch(Crossing.BLOCK, null, homeOf(7));
				assertFalse(Here.get().isAtRest(), "the turn goes on as if nothing had happened");
				isOver[0] = true;
			}
		});

		assertTrue(isOver[0]);
		assertStopped(0, 1, "Fault B", "changes a block");
	}

	@ParameterizedTest
	@EnumSource
	void aWriteOnOwnLandIsNone(AreaForm form) throws IOException {
		run(form, member -> Nets.touch(Crossing.BLOCK, null, homeOf(member)));
		assertStopped(0, 0);
	}

	@ParameterizedTest
	@EnumSource
	void afterACallThatNobodyExpectedTheTurnStaysAlone(AreaForm form) throws IOException {
		Thread game = Thread.currentThread();
		List<Object> seen = new ArrayList<>();

		run(form, member -> {
			if (member != 6) return;

			Here here = Here.get();
			seen.add(Exits.leave(Crossing.COMMAND, () -> {
				assertSame(game, Thread.currentThread());
				assertTrue(here.isAtRest());
				return "answer";
			}));
			assertTrue(here.staysAlone());
		});

		assertEquals(List.of("answer"), seen);
		assertStopped(0, 0);
		assertEquals(2, fork.rounds);
	}

	@ParameterizedTest
	@EnumSource
	void afterAKnownCallTheAreasGoOn(AreaForm form) throws IOException {
		run(form, member -> Exits.leave(Crossing.KILL, () -> member));
		assertStopped(0, 0);
		assertEquals(1, fork.rounds);
		assertEquals(MEMBERS, counts.calls[Crossing.KILL.ordinal()]);
		assertEquals(MEMBERS, counts.lateCalls());
	}

	/** Somebody else may want the lock before he comes to the end of his turn. */
	@ParameterizedTest
	@EnumSource
	void aLockMustNotBeHeldWhileATurnWaits(AreaForm form) throws IOException {
		Object lock = new StringBuilder();
		List<Object> seen = new ArrayList<>();

		run(form, member -> {
			if (member != 6) return;

			synchronized (lock) {
				seen.add(Exits.leave(Crossing.KILL, () -> "answer"));
			}
		});

		assertEquals(List.of("answer"), seen);
		assertStopped(1, 0, "Fault A", "holds the lock java.lang.StringBuilder", FaultsTest.class.getName());
	}

	/** The server thread knows nothing of it: what the call moves would stay moved when the turn takes everything back. */
	@ParameterizedTest
	@EnumSource
	void noTransactionMayBeOpenWhileATurnWaits(AreaForm form) throws IOException {
		List<Object> seen = new ArrayList<>();

		run(form, member -> {
			if (member != 6) return;

			try (Transaction transaction = Transaction.openOuter()) {
				seen.add(Exits.leave(Crossing.KILL, () -> "answer"));
				transaction.commit();
			}
		});

		assertEquals(List.of("answer"), seen);
		assertStopped(0, 1, "Fault B", "a player gets a kill while an item transaction is open");
	}

	/** That moves no items. */
	@ParameterizedTest
	@EnumSource
	void aTransactionMayBeOpenWhileAChunkIsLoaded(AreaForm form) throws IOException {
		run(form, member -> {
			try (Transaction transaction = Transaction.openOuter()) {
				Exits.waitForChunk(() -> null);
			}
		});

		assertStopped(0, 0);
		assertEquals(MEMBERS, counts.calls[Crossing.MISSING_CHUNK.ordinal()]);
	}

	/** Two turns are in the middle at the same time, and the call of the first one adds an entity around the second one. */
	private void disturb(Crossing first, Crossing second) {
		CyclicBarrier bothAreInTheMiddle = new CyclicBarrier(2);

		run(AreaForm.THREADS, member -> {
			if (member > 1) return;

			meet(bothAreInTheMiddle);
			Supplier<Object> call = () -> {
				if (member == 0) {
					Nets.touch(Crossing.NEW_ENTITY, null, homeOf(0)); // its own land
					Nets.touch(Crossing.NEW_ENTITY, null, homeOf(1));
				}

				return null;
			};

			Exits.leave(member == 0 ? first : second, call);
		});
	}

	@ParameterizedTest
	@CsvSource({"KILL, KILL", "KILL, MISSING_CHUNK", "MISSING_CHUNK, KILL", "FOREIGN_CHUNK, KILL"})
	void aCallMustNotTouchAnotherTurnThatWaits(Crossing first, Crossing second) throws IOException {
		disturb(first, second);
		assertStopped(0, 1, "Fault B", "adds an entity", "where another turn waits in the middle");
	}

	/** In vanilla too the tasks of the chunk queue run while a turn waits for a chunk. */
	@ParameterizedTest
	@CsvSource({"MISSING_CHUNK, MISSING_CHUNK", "FOREIGN_CHUNK, MISSING_CHUNK", "MISSING_CHUNK, FOREIGN_CHUNK"})
	void ifBothWaitForAChunkThatIsAsInVanilla(Crossing first, Crossing second) throws IOException {
		disturb(first, second);
		assertStopped(0, 0);
	}

	/** One of the two stands between two turns. Then the call may reach everything there. */
	@ParameterizedTest
	@EnumSource
	void aCallMayTouchWhoeverStandsBetweenTwoTurns(AreaForm form) throws IOException {
		run(form, member -> Exits.leave(Crossing.KILL, () -> {
			Nets.touch(Crossing.NEW_ENTITY, null, homeOf(member));
			if (form != AreaForm.THREADS) Nets.touch(Crossing.NEW_ENTITY, null, homeOf(member + 1));
			return null;
		}));
		assertStopped(0, 0);
	}

	/** An entity that is missing in a table is lost, so one broken note must not take the others with it. */
	@ParameterizedTest
	@EnumSource
	void aNoteThatFailsIsADamage(AreaForm form) throws IOException {
		List<Object> written = new CopyOnWriteArrayList<>(), made = new ArrayList<>(), seen = new ArrayList<>();
		CyclicBarrier bothHaveNotes = new CyclicBarrier(form == AreaForm.THREADS ? 2 : 1);

		run(form, member -> {
			if (member > 1) return;

			Notes notes = Here.get().notes;
			notes.add(() -> made.add("before " + member));
			notes.add(() -> {
				throw new IllegalStateException("the table is broken");
			});
			notes.add(() -> made.add("after " + member));
			written.addAll(List.of("before " + member, "after " + member));
			meet(bothHaveNotes);
			if (member == 0) seen.add(Exits.leave(Crossing.KILL, () -> Set.copyOf(made))); // all notes are made before it
		});

		assertEquals(List.of(Set.copyOf(written)), seen, "a turn in the middle must not hear of it");
		assertStopped(0, 1, "Fault B", "java.lang.IllegalStateException: the table is broken");
	}

	@ParameterizedTest
	@EnumSource
	void nobodyCanBeInTwoAreas(AreaForm form) throws IOException {
		UUID id = new UUID(1, 2);

		run(form, member -> {
			if (member == 6) Here.get().newcomers.add(id); // and again in the same area, which then refuses it
			if (member == 8) Here.get().newcomers.add(id);
		});
		assertStopped(0, 0);

		run(form, member -> {
			if (member == 6 || member == 7) Here.get().newcomers.add(id);
		});
		assertEquals(1, Guard.damages());
		assertTrue(Files.readString(file).contains(id.toString()));
	}

	/** The fork itself cannot do that, so the test takes a turn away. */
	@ParameterizedTest
	@EnumSource
	void nobodyGetsASecondTurn(AreaForm form) throws IOException {
		prepare(form, member -> {
			if (member == 6) hadTurn()[10] = true;
		});
		fork.run();
		finish();
		for (int member = 0; member < MEMBERS; member++) assertEquals(member == 10 ? 0 : 1, turns[member], "turns of " + member);
		assertStopped(0, 1, "Fault B", "second turn");
	}

	@ParameterizedTest
	@EnumSource
	void nobodyIsForgotten(AreaForm form) throws IOException {
		prepare(form, member -> {
			if (member == 6) hadTurn()[10] = false;
		});
		hadTurn()[10] = true;
		fork.run();
		finish();
		for (int member = 0; member < MEMBERS; member++) assertEquals(1, turns[member], "turns of " + member);
		assertEquals(List.of(10), afterwards);
		assertStopped(0, 1, "Fault B", "forgotten");
	}

	@ParameterizedTest
	@EnumSource
	void severalFaultsInOneRound(AreaForm form) throws IOException {
		run(form, member -> {
			if (member != 6) return;

			for (int times = 0; times < 2; times++) {
				synchronized (this) {
					Exits.leave(Crossing.KILL, () -> null);
				}

				Nets.touch(Crossing.BLOCK, null, homeOf(7));
			}
		});

		assertStopped(2, 2);
	}
}
