/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearmobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.areas.SideBySide;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.AbortableIterationConsumer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.Visibility;
import net.minecraft.world.phys.AABB;

class ClassCountsTest {
	private static final List<Class<? extends Thing>> TYPES = List.of(Golem.class, Animal.class, Cow.class);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static class Thing implements EntityAccess {
		BlockPos place;

		@Override
		public int getId() {
			return 0;
		}

		@Override
		public UUID getUUID() {
			return new UUID(0, 0);
		}

		@Override
		public BlockPos blockPosition() {
			return place;
		}

		@Override
		public AABB getBoundingBox() {
			return new AABB(place);
		}

		@Override
		public void setLevelCallback(EntityInLevelCallback callback) { }

		@Override
		public Stream<? extends EntityAccess> getSelfAndPassengers() {
			return Stream.of(this);
		}

		@Override
		public Stream<? extends EntityAccess> getPassengersAndSelf() {
			return Stream.of(this);
		}

		@Override
		public void setRemoved(Entity.RemovalReason reason) { }

		@Override
		public boolean isRemoved() {
			return false;
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}

		@Override
		public boolean isAlwaysTicking() {
			return false;
		}
	}

	private static class Animal extends Thing { }

	private static final class Cow extends Animal { }

	private static final class Golem extends Thing { }

	/** Things of one area, with the sections of the game around them. */
	private static final class World {
		private final ClassCounts counts;
		private final Random random;
		/** In blocks: the middle, and how far the things get from there. */
		private final int x, reach;
		private final EntitySectionStorage<Thing> storage = new EntitySectionStorage<>(Thing.class, chunk -> ChunkPos.getX(chunk) % 5 == 0 ? Visibility.HIDDEN : Visibility.TICKING);
		private final Long2ObjectOpenHashMap<ClassCounts.Cell> cells = new Long2ObjectOpenHashMap<>();
		private final List<Thing> all = new ArrayList<>();
		private final List<Boolean> answers = new ArrayList<>();
		private int nobody, somebody;

		private World(ClassCounts counts, int seed, int x, int reach) {
			this.counts = counts;
			this.random = new Random(seed);
			this.x = x;
			this.reach = reach;
		}

		private void add(Thing thing) {
			thing.place = somewhere(random.nextInt(60));
			add(thing, SectionPos.asLong(thing.place));
		}

		private void add(Thing thing, long section) {
			EntitySection<Thing> there = storage.getSection(section);

			if (there == null) {
				there = storage.getOrCreateSection(section);
				cells.put(section, counts.join(there, section));
			}

			there.add(thing);
			cells.get(section).added(thing);
		}

		private void remove(Thing thing) {
			long section = SectionPos.asLong(thing.place);
			EntitySection<Thing> there = storage.getSection(section);
			assertTrue(there.remove(thing));
			cells.get(section).removed(thing);

			if (there.isEmpty()) {
				storage.remove(section);
				cells.remove(section);
				counts.leave(there, section);
			}
		}

		private BlockPos somewhere(int y) {
			return new BlockPos(x + random.nextInt(2 * reach) - reach, y, random.nextInt(2 * reach) - reach);
		}

		private boolean finds(Class<? extends Thing> type, AABB box) {
			List<Thing> found = new ArrayList<>();
			storage.getEntities(EntityTypeTest.forClass(type), box, thing -> {
				found.add(thing);
				return AbortableIterationConsumer.Continuation.CONTINUE;
			});
			return !found.isEmpty();
		}

		private void changeSomething() {
			int dice = random.nextInt(4);

			if (dice == 0 && all.size() < 16) {
				Thing thing = List.of(new Animal(), new Cow(), new Golem()).get(random.nextInt(3));
				add(thing);
				all.add(thing);
			} else if (dice == 1 && !all.isEmpty()) {
				remove(all.remove(random.nextInt(all.size())));
			} else if (!all.isEmpty()) {
				Thing thing = all.get(random.nextInt(all.size()));
				remove(thing);
				add(thing);
			}
		}

		/** @param known how many of the classes are looked for */
		private void search(int known) {
			Class<? extends Thing> type = TYPES.get(random.nextInt(known));
			AABB box = new AABB(somewhere(30)).inflate(random.nextInt(70), 30, random.nextInt(70));
			boolean found = finds(type, box), answer = counts.hasNobodyIn(type, box);
			answers.add(answer);

			if (answer) {
				nobody++;
				assertTrue(!found, () -> type + " in " + box);
			} else if (found) {
				somebody++;
			}
		}
	}

	@Test
	void saysNobodyOnlyIfTheGameFindsNobody() {
		World world = new World(new ClassCounts(), 1, 0, 300);

		for (int i = 0; i < 40_000; i++) {
			world.changeSomething();
			world.search(i < 1000 ? 1 : 3); // the classes become known one after the other, when there are entities already
		}

		assertTrue(world.nobody > 10_000 && world.somebody > 1000, "nobody " + world.nobody + ", somebody " + world.somebody);
	}

	@Test
	void noLongerCountsWhoHasLeft() {
		World world = new World(new ClassCounts(), 1, 0, 300);
		AABB everywhere = new AABB(-20, 0, -20, 20, 60, 20);
		Cow cow = new Cow();
		assertTrue(world.counts.hasNobodyIn(Animal.class, everywhere));
		cow.place = BlockPos.ZERO;
		world.add(cow, 0);
		assertTrue(!world.counts.hasNobodyIn(Animal.class, everywhere));
		world.remove(cow);
		assertTrue(world.counts.hasNobodyIn(Animal.class, everywhere));
	}

	@Test
	void hasRoomForManyClasses() {
		ClassCounts counts = new ClassCounts();
		World world = new World(counts, 1, 0, 300);
		AABB here = new AABB(BlockPos.ZERO);
		Cow cow = new Cow();
		cow.place = BlockPos.ZERO;
		world.add(cow, 0);
		List<Class<?>> others = List.of(Integer.class, Long.class, Byte.class, Short.class, Float.class, Double.class, String.class, List.class, Random.class, UUID.class,
				BlockPos.class, AABB.class, ChunkPos.class, SectionPos.class, Stream.class, Bootstrap.class, Golem.class, SharedConstants.class, World.class);
		for (Class<?> other : others) assertTrue(counts.hasNobodyIn(other, here));

		assertFalse(counts.hasNobodyIn(Cow.class, here));
		world.remove(cow);
		assertTrue(counts.hasNobodyIn(Cow.class, here));
	}

	@Test
	@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void areasOnSeveralThreadsGetTheSameAnswers() {
		for (int seed = 0; seed < 5; seed++) assertEquals(answers(seed, false), answers(seed, true));
	}

	private static List<List<Boolean>> answers(int seed, boolean onThreads) {
		int areas = 4;
		ClassCounts counts = new ClassCounts();
		SideBySide level = new SideBySide(areas, onThreads);
		List<World> worlds = new ArrayList<>(), between = new ArrayList<>();

		for (int area = 0; area < areas; area++) {
			worlds.add(new World(counts, seed * 100 + area, area * SideBySide.CHUNKS_APART * 16, 300));
			between.add(new World(counts, seed * 100 + area, -5000, 30)); // all of them meet there
		}

		// without them the cells would go together with the others, and every mistake with them
		World keeper = new World(counts, seed, -5000, 30);
		for (int i = 0; i < 50; i++) keeper.add(new Thing());

		for (int tick = 0; tick < 60; tick++) {
			int known = Math.min(3, 1 + tick / 20);
			List<List<Runnable>> turns = new ArrayList<>();

			for (int area = 0; area < areas; area++) {
				World world = worlds.get(area), other = between.get(area);

				turns.add(Collections.nCopies(100, () -> {
					world.changeSomething();
					other.changeSomething();
					world.search(known);
				}));
			}

			level.run(turns);
		}

		between.forEach(world -> world.all.forEach(world::remove));

		for (Class<? extends Thing> type : TYPES) assertTrue(counts.hasNobodyIn(type, new AABB(-5030, 0, -30, -4970, 60, 30)), "one got lost where they met");

		assertTrue(worlds.stream().allMatch(world -> world.nobody > 1000 && world.somebody > 100));
		return worlds.stream().map(world -> world.answers).toList();
	}
}
