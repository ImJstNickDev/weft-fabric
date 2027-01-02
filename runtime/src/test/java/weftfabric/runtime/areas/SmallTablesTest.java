/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;

import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;

/** The tables that {@link TablesTest} has no use for. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class SmallTablesTest {
	private static final int THREADS = 4, CHUNKS = 200, BEDS = 100;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Each thread has chunks of its own, and all of them are in one table. */
	@Test
	void listenersOfAllThreadsAreKept() throws Exception {
		ListenerTable<String> table = new ListenerTable<>(new Long2ReferenceOpenHashMap<>());

		try (ExecutorService threads = Executors.newFixedThreadPool(THREADS)) {
			List<Future<Long2ReferenceOpenHashMap<String>>> all = IntStream.range(0, THREADS).mapToObj(thread -> threads.submit(() -> changeAtRandom(table, thread))).toList();
			int size = 0;

			for (Future<Long2ReferenceOpenHashMap<String>> one : all) {
				size += one.get().size();
				one.get().long2ReferenceEntrySet().forEach(entry -> assertEquals(entry.getValue(), table.get(entry.getLongKey())));
			}

			assertEquals(size, table.size());
		}
	}

	private static Long2ReferenceOpenHashMap<String> changeAtRandom(ListenerTable<String> table, int thread) {
		Long2ReferenceOpenHashMap<String> own = new Long2ReferenceOpenHashMap<>();
		Random luck = new Random(thread);

		for (int i = 0; i < 20_000; i++) {
			long chunk = luck.nextInt(CHUNKS) * THREADS + thread;

			if (luck.nextBoolean()) {
				assertEquals(own.put(chunk, "listener " + i), table.put(chunk, "listener " + i));
			} else {
				assertEquals(own.remove(chunk), table.remove(chunk));
			}

			long asked = luck.nextInt(CHUNKS) * THREADS + thread;
			assertEquals(own.get(asked), table.get(asked));
		}

		return own;
	}

	/** Where nobody has land, two areas can find the same bed. Only one of them gets it, and the other one tries the next. */
	@Test
	void everyBedIsTakenOnce() throws Exception {
		PoiManager points = openPoints();
		for (int i = 0; i < BEDS; i++) points.add(new BlockPos(i % 10, 0, i / 10), BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(PoiTypes.HOME));

		try (ExecutorService threads = Executors.newFixedThreadPool(THREADS)) {
			List<Future<List<BlockPos>>> all = IntStream.range(0, THREADS).mapToObj(thread -> threads.submit(() -> takeBeds(points))).toList();
			List<BlockPos> taken = new ArrayList<>();
			for (Future<List<BlockPos>> one : all) taken.addAll(one.get());

			assertEquals(BEDS, taken.size());
			assertEquals(BEDS, new HashSet<>(taken).size());
		}
	}

	private static PoiManager openPoints() {
		HollowLevel level = new HollowLevel(HollowLevel.Protection.ALL);

		for (int x = -4; x <= 4; x++) {
			for (int z = -4; z <= 4; z++) level.openPoints(x, z);
		}

		return level.points;
	}

	private static List<BlockPos> takeBeds(PoiManager points) {
		List<BlockPos> taken = new ArrayList<>();

		while (PointsOfInterest.take(points, type -> true, (type, at) -> true, BlockPos.ZERO, 32, HollowLevel::acquire).orElse(null) instanceof BlockPos bed) taken.add(bed);

		return taken;
	}

	@Test
	void allQuestionsCanBeAskedAtTheStart() {
		int[][] slots = new int[4][];
		int[] before = {0, 1};
		slots[2] = before;
		FirstQuestions.fillSlots(slots);

		assertArrayEquals(new int[][] {{}, {0}, {0, 1}, {0, 1, 2}}, slots);
		assertSame(before, slots[2], "somebody may have it already");
		FirstQuestions.askAttributes();
		FirstQuestions.askNames();
	}
}
