/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.fail;

import java.time.Duration;
import java.util.Collection;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import weftfabric.runtime.areas.HollowLevel.Protection;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

/** The tables of a level have to end up as in vanilla, whoever ran the turns. */
@Timeout(value = 120, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class TablesTest {
	private static final int TURNS = 1500;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		// without data packs nothing belongs to a village
		HollowLevel.call(BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(PoiTypes.MEETING), "bindTags", Collection.class, List.of(PoiTypeTags.VILLAGE));
	}

	/** The original tables, one area after the other. */
	private static Crowd vanilla(long seed, int areas, int lateCalls) {
		Crowd crowd = new Crowd(Protection.NONE, seed, areas, lateCalls);
		crowd.run(AreaForm.ONE, TURNS);
		return crowd;
	}

	/** Names the first line that is different. */
	private static void compare(String vanilla, String ours, String what) {
		String[] expected = vanilla.split("\n"), found = ours.split("\n");

		for (int line = 0; line < Math.min(expected.length, found.length); line++) {
			assertEquals(expected[line], found[line], what + ", line " + line);
		}

		assertEquals(expected.length, found.length, what);
	}

	/** With turns alone in the middle of a round the order between areas would depend on who was faster. */
	private record Together(AreaForm form) implements Fork.Form {
		@Override
		public int threads(int areas) {
			return form.threads(areas);
		}

		@Override
		public void run(Round round) {
			form.run(round);
		}

		@Override
		public boolean makesRoom() {
			return false;
		}

		@Override
		public void close() {
			form.close();
		}
	}

	@ParameterizedTest
	@EnumSource
	void allTablesAreAsInVanilla(AreaForm form) {
		for (int seed = 0; seed < 12; seed++) {
			int areas = 1 + seed % 4;
			Crowd vanilla = vanilla(seed, areas, 0);
			Crowd crowd = new Crowd(Protection.ALL, seed, areas, 0);
			crowd.run(new Together(form), TURNS);

			compare(vanilla.describeViews(), crowd.describeViews(), "what the turns have seen, seed " + seed);
			compare(vanilla.describeTables(), crowd.describeTables(), "seed " + seed);
		}
	}

	/** When the others stand depends on who was faster, and with it the order between areas. Inside an area it does not. */
	@ParameterizedTest
	@EnumSource
	void lateCallsChangeNothingInsideAnArea(AreaForm form) {
		for (int seed = 0; seed < 12; seed++) {
			int areas = 2 + seed % 3;
			Crowd vanilla = vanilla(seed, areas, 20);
			Crowd crowd = new Crowd(Protection.ALL, seed, areas, 20);
			crowd.run(new Together(form), TURNS);

			compare(vanilla.describeViews(), crowd.describeViews(), "what the turns have seen, seed " + seed);
			for (int area = 0; area < areas; area++) compare(vanilla.describeTables(area), crowd.describeTables(area), "area " + area + ", seed " + seed);
		}
	}

	/** Threads that no other test waits for, because one of them may never come back. */
	private static final class OwnThreads implements Fork.Form {
		private final AreaThreads threads = new AreaThreads();

		@Override
		public int threads(int areas) {
			return threads.wake(areas);
		}

		@Override
		public void run(Round round) {
			threads.run(round);
		}

		@Override
		public boolean makesRoom() {
			return false;
		}

		@Override
		public void close() {
			threads.sleep();
		}
	}

	/**
	 * Each protection is needed: without it the tables are wrong, a turn sees something wrong, or there is an exception. It can
	 * also happen that a thread searches for ever in a broken table.
	 */
	@ParameterizedTest
	@EnumSource
	void nothingWorksWithoutAProtection(Protection missing) {
		OwnThreads threads = new OwnThreads();

		for (int seed = 0; seed < 200; seed++) {
			Crowd vanilla = vanilla(seed, 4, 0);
			Crowd crowd = new Crowd(Protection.allBut(missing), seed, 4, 0);

			try {
				assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
					crowd.run(threads, TURNS);
					compare(vanilla.describeViews(), crowd.describeViews(), "views");
					compare(vanilla.describeTables(), crowd.describeTables(), "tables");
				});
			} catch (RuntimeException | AssertionError e) {
				threads.close(); // only the one that is lost goes on
				return;
			}
		}

		fail("nobody misses " + missing);
	}
}
