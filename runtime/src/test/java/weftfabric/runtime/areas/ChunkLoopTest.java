/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.PotentialCalculator;
import net.minecraft.world.level.chunk.LevelChunk;

/** Whoever runs the turns of the chunks, the same mobs come, the same plants grow and the numbers are the same. */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ChunkLoopTest {
	private static final int TICKS = 30, RANDOM_TICKS = 20;
	private static final List<MobCategory> CATEGORIES = List.of(MobCategory.MONSTER, MobCategory.AMBIENT);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static AreaSpawns.LevelNumbers numbers(SpawnState state) {
		return (AreaSpawns.LevelNumbers) state;
	}

	/** One world after some ticks. */
	private static final class Run {
		private final SpawnLevel level;
		private final OpenSpawnState.NearPlayers nearPlayers;
		private final SpawnState state;

		private Run(long seed, boolean isOneArea, boolean hasCharges) {
			level = SpawnLevel.create(seed, isOneArea, hasCharges);
			nearPlayers = new OpenSpawnState.NearPlayers(level.getChunkSource().chunkMap);
			state = OpenSpawnState.create(1000, new Object2IntOpenHashMap<>(), new PotentialCalculator(), nearPlayers);
			// a few mobs are there already
			for (LevelChunk chunk : level.order.subList(0, 20)) nearPlayers.addMob(chunk.getPos(), MobCategory.MONSTER);
			numbers(state).weft$mobs().addTo(MobCategory.MONSTER, 20);
		}

		/** As the game does it without us. */
		private Run withoutAreas() {
			forEachTick((order, draw) -> {
				for (LevelChunk chunk : order) {
					level.startTurn(Luck.seedOf(draw, chunk.getPos().toLong()));
					spawn(chunk, state);
				}

				for (LevelChunk chunk : level.order) {
					level.startTurn(Luck.seedOf(draw + 1, chunk.getPos().toLong()));
					level.tickChunk(chunk, RANDOM_TICKS);
				}
			});
			return this;
		}

		private Run withAreas(AreaForm form) {
			Here.startGame();

			forEachTick((order, draw) -> {
				ChunkLoop loop = new ChunkLoop(level.ground(), null, draw);
				Set<Here> growing = ConcurrentHashMap.newKeySet();

				for (LevelChunk chunk : order) {
					loop.addSpawning(chunk, state, (next, seen) -> {
						assertFalse(growing.contains(Here.get()), "an area first lets all its mobs spawn");
						spawn(next, seen);
					});
				}

				loop.begin();
				loop.addGrowing(chunk -> {
					growing.add(Here.get());
					level.tickChunk(chunk, RANDOM_TICKS);
				}, turn -> level.order.forEach(turn));
				new Fork<>(level.ground(), form, loop, loop.members()).run();
				loop.end();
			});
			return this;
		}

		private interface Tick {
			void run(List<LevelChunk> order, long draw);
		}

		private void forEachTick(Tick action) {
			Random random = new Random(7);

			for (int tick = 0; tick < TICKS; tick++) {
				List<LevelChunk> order = new ArrayList<>(level.order);
				Collections.shuffle(order, random);
				action.run(order, random.nextLong());
			}
		}

		/** What the game does in {@code tickSpawningChunk}. Each attempt is foretold as in the feature {@code spawn-attempts}. */
		private void spawn(LevelChunk chunk, SpawnState seen) {
			for (MobCategory category : CATEGORIES) {
				boolean mayCome = numbers(seen).weft$nearPlayers().canSpawn(category, chunk.getPos());
				long before = level.generator(), foretold = level.walk().tryWithoutMob(chunk, category, before);
				NaturalSpawner.spawnForChunk(level, chunk, seen, List.of(category));
				if (!mayCome || foretold != SpawnWalk.UNDECIDED) assertEquals(mayCome ? foretold : before, level.generator());
			}

			Here here = Here.get();
			if (here != null && (chunk.getPos().x + chunk.getPos().z) % 20 == 0) here.callAtRest(() -> null);
		}
	}

	private static void compare(Run expected, Run found, String what) {
		List<String> mobs = new ArrayList<>(expected.level.mobs), foundMobs = new ArrayList<>(found.level.mobs);
		Collections.sort(mobs);
		Collections.sort(foundMobs);
		assertEquals(mobs, foundMobs, what);
		assertEquals(expected.level.plants(), found.level.plants(), what);
		assertEquals(expected.state.getMobCategoryCounts(), found.state.getMobCategoryCounts(), what);

		for (int place = 0; place < SpawnLevel.PLACES; place++) {
			ServerPlayer player = expected.level.players().get(place), other = found.level.players().get(place);
			assertEquals(expected.nearPlayers.weft$mobsNear(player), found.nearPlayers.weft$mobsNear(other), what);
		}

		for (LevelChunk chunk : expected.level.order) {
			BlockPos pos = chunk.getPos().getBlockAt(3, 5, 9);
			// added up in another order
			assertEquals(numbers(expected.state).weft$charges().getPotentialEnergyChange(pos, 1), numbers(found.state).weft$charges().getPotentialEnergyChange(pos, 1), 1e-9, what);
		}
	}

	@Test
	void anyNumberOfAreasGivesTheWorldOfOneThread() {
		for (long seed = 1; seed <= 2; seed++) {
			Run expected = new Run(seed, true, false).withoutAreas();
			assertTrue(expected.level.mobs.size() > 100, () -> "only " + expected.level.mobs.size() + " mobs");
			assertTrue(expected.level.players().stream().anyMatch(player -> expected.nearPlayers.weft$mobsNear(player).getInt(MobCategory.AMBIENT) >= MobCategory.AMBIENT.getMaxInstancesPerChunk()), "no cap was reached");
			assertNotEquals(expected.level.plants(), new Run(seed, true, false).level.plants(), "nothing has grown");

			for (AreaForm form : AreaForm.values()) {
				compare(expected, new Run(seed, true, false).withAreas(form), "one area, form " + form);
				compare(expected, new Run(seed, false, false).withAreas(form), "four areas, form " + form);
			}
		}
	}

	/** They work at any distance, and an area does not see the new ones of others before the next tick. */
	@Test
	void chargesDependOnTheAreasButNotOnTheThreads() {
		for (long seed = 1; seed <= 2; seed++) {
			Run ofOneThread = new Run(seed, true, true).withoutAreas(), ofAreas = new Run(seed, false, true).withAreas(AreaForm.ONE);
			assertTrue(numbers(ofAreas.state).weft$charges().getPotentialEnergyChange(BlockPos.ZERO, 1) > 0, "no mob has a charge");

			for (AreaForm form : AreaForm.values()) {
				compare(ofOneThread, new Run(seed, true, true).withAreas(form), "one area, form " + form);
				compare(ofAreas, new Run(seed, false, true).withAreas(form), "four areas, form " + form);
			}
		}
	}

	@Test
	void lightningIsSeenBeforeTheTurn() {
		Here.startGame();
		Run run = new Run(1, false, false);
		AtomicInteger flashes = new AtomicInteger();
		int alone = 0;

		for (boolean isStorm : new boolean[] {true, false}) {
			run.level.isStorm = isStorm;

			for (long draw = 0; draw < 1000; draw++) {
				ChunkLoop loop = new ChunkLoop(run.level.ground(), null, draw * 77);

				for (LevelChunk chunk : run.level.order) {
					loop.addSpawning(chunk, run.state, (next, seen) -> {
						// the first number that the game draws in tickThunder
						if (isStorm && Here.get().random().nextInt(100000) == 0) {
							flashes.incrementAndGet();
							assertTrue(Here.get().isAtRest());
						}
					});
				}

				Fork<Object> fork = new Fork<>(run.level.ground(), AreaForm.THREADS, loop, loop.members());
				fork.run();
				alone += fork.aloneTurns;
				loop.end();
			}
		}

		assertTrue(flashes.get() > 0);
		assertEquals(flashes.get(), alone);
	}
}
