/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** Two areas with two turns each. What a turn does is up to the test. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class HereTest {
	private static final int FAR = 64;

	private final Land land = new Land();
	private final LevelGround ground = new LevelGround(null, land);

	private record Member(int chunkX, int number) { }

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void makeLand() {
		land.join(0, 0, null);
		land.join(FAR, 0, null);
	}

	private void run(AreaForm form, @Nullable Member alone, Consumer<Member> turn) {
		Here.startGame(); // each test has a thread of its own
		List<Member> members = List.of(new Member(0, 0), new Member(FAR, 1), new Member(0, 2), new Member(FAR, 3));
		ground.searchAreas();

		new Fork<>(ground, form, new Fork.Loop<Member>() {
			@Override
			public @Nullable Area areaOf(Member member) {
				return land.cellAt(member.chunkX, 0).area;
			}

			@Override
			public boolean isUnknown(Member member) {
				return false;
			}

			@Override
			public Fork.When ask(Member member, Area area) {
				return member.equals(alone) ? Fork.When.ALONE : Fork.When.BESIDE;
			}

			@Override
			public void turn(Member member) {
				turn.accept(member);
			}
		}, members).run();
	}

	@Test
	void everyTurnKnowsItsArea() {
		for (AreaForm form : AreaForm.values()) {
			List<Here> seen = new ArrayList<>();
			assertNull(Here.get());

			run(form, null, member -> {
				Here here = Here.get();
				assertFalse(here.isAtRest());
				assertSame(here, Turn.get());
				assertFalse(here.isForeign(null, member.chunkX, 0));
				assertTrue(here.isForeign(null, FAR - member.chunkX, 0));
				assertTrue(here.isOutside(null, FAR - member.chunkX, 0));
				assertFalse(here.isForeign(null, FAR / 2, 0), "nobody is there");
				assertTrue(here.isOutside(null, FAR / 2, 0));

				synchronized (seen) {
					seen.add(here);
				}
			});

			assertEquals(4, seen.size());
			assertEquals(2, seen.stream().distinct().count());
			assertNull(Here.get());
			assertNull(Turn.get());
		}
	}

	@Test
	void anAloneTurnHasItsAreaButIsAtRest() {
		Member alone = new Member(0, 2);

		for (AreaForm form : AreaForm.values()) {
			run(form, alone, member -> {
				assertEquals(member.equals(alone), Here.get().isAtRest());
				if (member.equals(alone)) assertNull(Turn.get(), "it may reach everything");
			});
		}
	}

	@Test
	void aLateCallTakesTheAreaAlong() {
		Thread server = Thread.currentThread();

		for (AreaForm form : AreaForm.values()) {
			run(form, null, member -> {
				Here mine = Here.get();

				String answer = mine.callAtRest(() -> {
					assertSame(server, Thread.currentThread());
					assertSame(mine, Here.get());
					assertTrue(mine.isAtRest());
					assertNull(Turn.get());
					return mine.callAtRest(() -> "call " + member.number); // at once
				});

				assertEquals("call " + member.number, answer);
				assertSame(mine, Here.get());
				assertFalse(mine.isAtRest());
			});

			assertNull(Here.get());
		}
	}

	@Test
	void theAreaIsForgottenAfterAnException() {
		for (AreaForm form : AreaForm.values()) {
			assertThrows(ArithmeticException.class, () -> run(form, null, member -> Here.get().callAtRest(() -> 1 / (member.number - 3))));
			assertNull(Here.get());
			assertFalse(ground.isFrozen());
		}
	}

	@Test
	void landThatATurnLoadsIsItsOwn() {
		for (AreaForm form : AreaForm.values()) {
			int between = 4 * (form.ordinal() + 1); // beside the first area, later beside what came before

			run(form, null, member -> {
				Here here = Here.get();
				if (member.number == 0) here.callAtRest(() -> land.join(between, 0, null));
				if (member.chunkX == 0) assertFalse(here.isOutside(null, between, 0), form.toString());
			});

			assertFalse(land.hasChanged(), "cut again at the end of the round");
			assertSame(land.cellAt(0, 0).area, land.cellAt(between, 0).area);
			assertNull(land.join(-FAR * (form.ordinal() + 1), 0, null).area, "only what a turn loads");
		}
	}

	/** While a turn waits for a chunk, the game also loads those around somebody else. */
	@Test
	void landBesideAnotherAreaEndsTheRound() {
		for (AreaForm form : AreaForm.values()) {
			int beside = FAR - 4 * (form.ordinal() + 1); // beside the second area, later beside what came before
			List<Integer> turns = Collections.synchronizedList(new ArrayList<>());

			run(form, null, member -> {
				Here here = Here.get();

				if (member.number == 0) {
					here.callAtRest(() -> land.join(beside, 0, null));
					assertTrue(ground.round().isOver(), form.toString());
				}

				assertEquals(member.number == 2, here.isForeign(null, beside, 0), "turn " + member.number + ", " + form);
				turns.add(member.number);
			});

			assertEquals(List.of(0, 1, 2, 3), turns.stream().sorted().toList());
			assertSame(land.cellAt(FAR, 0).area, land.cellAt(beside, 0).area);
		}
	}

	@Test
	void notesWaitUntilAllStand() {
		for (AreaForm form : AreaForm.values()) {
			List<Integer> made = new ArrayList<>();

			run(form, null, member -> {
				Here.get().notes.add(() -> {
					assertTrue(Here.get() == null || Here.get().isAtRest());
					made.add(member.number);
				});
			});

			assertEquals(List.of(0, 2, 1, 3), made, form.toString());
		}
	}

	@Test
	void theLuckOfATurnDependsOnNothingElse() {
		List<Integer> first = draw(AreaForm.ONE);
		for (AreaForm form : AreaForm.values()) assertEquals(first, draw(form));
		assertEquals(4, first.stream().distinct().count());
	}

	private List<Integer> draw(AreaForm form) {
		Integer[] ret = new Integer[4];

		run(form, null, member -> {
			Here here = Here.get();
			here.startTurn(member, Luck.seedOf(12345, member.number));
			if (member.number == 0) here.random().nextLong(); // one more than the others
			ret[member.number] = here.random().nextInt();
		});

		return List.of(ret);
	}

	@Test
	void otherThreadsWorkForNobody() {
		AtomicReference<Object> seen = new AtomicReference<>();

		run(AreaForm.ONE, null, member -> {
			Thread other = new Thread(() -> seen.set(Here.get() == null ? "nobody" : "an area"));
			other.start();

			try {
				other.join();
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		});

		assertEquals("nobody", seen.get());
	}
}
