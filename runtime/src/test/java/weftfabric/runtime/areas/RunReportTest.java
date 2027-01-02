/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

/** The numbers about areas that run side by side. */
class RunReportTest {
	private static final int FAR = 64;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void letAreasRun(@TempDir Path server) {
		Guard.start(server.resolve("areas-stopped.txt"));
	}

	/** One loop of two areas: two turns of a dying mob, two late calls and two notes. */
	private static RunCounts run(AreaForm form, LevelGround ground) {
		ground.searchAreas();

		Fork<Integer> fork = new Fork<>(ground, form, new Fork.Loop<Integer>() {
			@Override
			public @Nullable Area areaOf(Integer member) {
				return ground.land().cellAt(member % 2 * FAR, 0).area;
			}

			@Override
			public boolean isUnknown(Integer member) {
				return false;
			}

			@Override
			public Fork.When ask(Integer member, Area area) {
				if (member != 4 && member != 5) return Fork.When.BESIDE;

				Here.get().tally.addAlone(Reason.DYING); // as in EntityLoop
				return Reason.DYING.when;
			}

			@Override
			public void turn(Integer member) {
				if (member == 0 || member == 1) Here.get().notes.add(() -> { });
				if (member == 2) Exits.leave(Crossing.KILL, () -> null);
				if (member == 3) Here.get().callAtRest(() -> null);

				for (long start = System.nanoTime(); System.nanoTime() - start < 200_000;) Thread.onSpinWait();
			}
		}, List.of(0, 1, 2, 3, 4, 5, 6, 7));

		fork.run();
		return ground.endFork(fork);
	}

	@ParameterizedTest
	@EnumSource
	void theNumbersFitWhatHappened(AreaForm form) {
		Here.startGame();
		Land land = new Land();
		land.join(0, 0, null);
		land.join(FAR, 0, null);
		LevelGround ground = new LevelGround(null, land);
		Counts counts = new Counts();
		counts.ticks = 2;

		for (int tick = 0; tick < 2; tick++) {
			RunCounts tickCounts = run(form, ground);
			assertEquals(1, tickCounts.forks);
			assertEquals(form == AreaForm.ONE || form == AreaForm.SHUFFLED ? 2 : 1, tickCounts.rounds);
			long parts = tickCounts.rounds + tickCounts.stops;
			assertTrue(parts == 2 || parts == 3 && form == AreaForm.THREADS, parts + " although at most each of the two stops the other one");
			assertEquals(2, tickCounts.aloneTurns);
			assertEquals(2, tickCounts.alone[Reason.DYING.ordinal()]);
			assertEquals(1, tickCounts.calls[Crossing.KILL.ordinal()]);
			assertEquals(1, tickCounts.calls[Crossing.values().length]);
			assertEquals(2, tickCounts.lateCalls());
			assertEquals(2, tickCounts.notes);
			assertTrue(tickCounts.aloneNanos >= 400_000);
			assertTrue(tickCounts.areaNanos >= 1_200_000 && tickCounts.dearestNanos >= 600_000 && tickCounts.dearestNanos < tickCounts.areaNanos);
			if (form == AreaForm.ONE || form == AreaForm.SHUFFLED) assertTrue(tickCounts.threadNanos >= tickCounts.areaNanos, "nobody works longer than the round");
			assertEquals(tickCounts.roundNanos * (form == AreaForm.THREADS ? 2 : 1), tickCounts.threadNanos);
			counts.entityRuns.add(tickCounts);
		}

		Counts total = new Counts();
		total.add(counts);
		total.add(counts);
		assertEquals(4, total.entityRuns.forks);
		assertEquals(8, total.entityRuns.lateCalls());
		assertArrayEquals(new long[Reason.values().length], total.chunkRuns.alone);

		String text = String.join("\n", new RunReport(total).lines());
		assertTrue(text.matches("(?s).*rounds +[12]\\.00 +0\\.00\n.*"), text);
		assertTrue(text.contains("   2.000 " + Reason.DYING.text), text);
		assertFalse(text.contains("its whole area was alone"), text);
		assertTrue(text.contains("in the middle of a turn: 8"), text);
		assertTrue(text.matches("(?s).*\n +4 times  a player gets a kill \\(KILL\\)\n +4 times  something that the engine needed for itself.*"), text);
	}

	@Test
	void aReportAboutNothingIsPossible() {
		String text = String.join("\n", new RunReport(new Counts()).lines());
		assertFalse(text.contains("NaN") || text.contains("Infinity"), text);
	}
}
