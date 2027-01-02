/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.mixin.areas.ContextLevelAccessor;
import weftfabric.runtime.mixin.areas.ContextNavigationAccessor;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

/** What every area has for itself: four areas at once do the same as four worlds one after the other. */
@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ContextsTest {
	private static final int AREAS = 4, TURNS = 400, FAR = 64;
	/** The third turn of an area makes a longer chain of block updates than this. */
	private static final int LIMIT = 30;
	private static final long FIRST_TICK = 1000;
	private static sun.misc.Unsafe unsafe;
	private static Field range;

	@BeforeAll
	static void startGame() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		unsafe = (sun.misc.Unsafe) field.get(null);
		range = TargetingConditions.class.getDeclaredField("range");
		range.setAccessible(true);
	}

	/** Has the fields of the real one that the engine asks for. Its constructor never runs. */
	private static final class HollowLevel extends ServerLevel implements ContextLevelAccessor, ContextNavigationAccessor {
		private int luck;
		private long tick;

		private HollowLevel() {
			super(null, null, null, null, null, null, false, 0, null, false, null);
		}

		@Override
		public int weft$randValue() {
			return luck;
		}

		@Override
		public void weft$setRandValue(int value) {
			luck = value;
		}

		@Override
		public long weft$subTickCount() {
			return tick;
		}

		@Override
		public void weft$setSubTickCount(long count) {
			tick = count;
		}

		@Override
		public CollectingNeighborUpdater weft$neighborUpdater() {
			throw new AssertionError();
		}

		@Override
		public void weft$setNeighborUpdater(CollectingNeighborUpdater updater) {
			throw new AssertionError();
		}

		@Override
		public boolean weft$isUpdatingNavigations() {
			throw new AssertionError("the one of the level");
		}

		@Override
		public void weft$setUpdatingNavigations(boolean isUpdating) {
			throw new AssertionError("the one of the level");
		}
	}

	private record Member(int area, int number) { }

	/** A level and everything that its turns have seen, for each area in the order of its turns. */
	private static final class World {
		private final HollowLevel level;
		private final Land land = new Land();
		private final AtomicInteger entities = new AtomicInteger(AREAS * EntityNumbers.BLOCK);
		private final TargetingConditions conditions = TargetingConditions.forCombat().range(16);
		private final boolean isCalm;
		private final List<List<Object>> seen = new ArrayList<>();
		private final List<List<Integer>> entityNumbers = new ArrayList<>();
		private final List<List<Long>> ticks = new ArrayList<>();

		/** @param isCalm whether nobody makes a late call or has to be alone */
		private World(boolean isCalm) throws ReflectiveOperationException {
			this.isCalm = isCalm;
			level = (HollowLevel) unsafe.allocateInstance(HollowLevel.class);
			level.tick = FIRST_TICK;
			Field random = Level.class.getDeclaredField("random");
			random.setAccessible(true);
			random.set(level, new LevelRandom(level, RandomSource.create(1)));

			for (int area = 0; area < AREAS; area++) {
				seen.add(new ArrayList<>());
				entityNumbers.add(new ArrayList<>());
				ticks.add(new ArrayList<>());
			}
		}

		private World run(AreaForm form, int firstArea, int lastArea) {
			Here.startGame(); // each test has a thread of its own
			List<Member> members = new ArrayList<>();
			for (int area = firstArea; area <= lastArea; area++) land.join(area * FAR, 0, null);

			for (int number = 0; number < TURNS; number++) {
				for (int area = firstArea; area <= lastArea; area++) members.add(new Member(area, number));
			}

			LevelGround ground = new LevelGround(level, land, new LevelNumbers(level, entities));

			new Fork<>(ground, form, new Fork.Loop<Member>() {
				@Override
				public @Nullable Area areaOf(Member member) {
					return land.cellAt(member.area * FAR, 0).area;
				}

				@Override
				public boolean isUnknown(Member member) {
					return false;
				}

				@Override
				public Fork.When ask(Member member, Area area) {
					return !isCalm && (member.number + member.area) % 50 == 7 ? Fork.When.ALONE : Fork.When.BESIDE;
				}

				@Override
				public void turn(Member member) {
					Here here = Here.get();
					here.startTurn(member, Luck.seedOf(12345, member.area * TURNS + member.number));
					takeTurn(here, member);
				}
			}, members).run();

			assertNull(Here.get());
			return this;
		}

		/** Uses everything that an area has for itself as the game does, and writes down what it gets. */
		private void takeTurn(Here here, Member member) {
			List<Object> seen = this.seen.get(member.area);
			RandomSource random = level.random;
			seen.add(random.nextInt());
			seen.add(random.nextGaussian()); // keeps a second number, which the next turn must not get
			seen.add(random.fork().nextLong());

			for (int i = random.nextInt(4); i > 0; i--) {
				ContextFields.setRandValue(level, ContextFields.randValue(level) * 3 + 1013904223);
				seen.add(ContextFields.randValue(level));
			}

			seen.add(Here.lootNumbers(level, () -> {
				assertTrue(here.isAtRest());
				return RandomSource.create(member.number);
			}).nextLong());

			for (int i = random.nextInt(8); i > 0; i--) {
				int number = here.entityNumbers.next(entities).incrementAndGet();
				entityNumbers.get(member.area).add(number);
				seen.add((number - 1) % EntityNumbers.BLOCK);
			}

			TargetingConditions conditions = here.targets(0, this.conditions);
			assertSame(conditions, here.targets(0, this.conditions));
			if (random.nextInt(3) == 0) conditions.range(random.nextInt(50));
			seen.add(rangeOf(conditions)); // maybe the one that another mob has left there

			updateBlocks(here, member, random);
			scheduleTick(member);
		}

		/** Blocks that change because others have changed. */
		private void updateBlocks(Here here, Member member, RandomSource random) {
			List<Object> seen = this.seen.get(member.area);
			RedStoneWireBlock wire = (RedStoneWireBlock) Blocks.REDSTONE_WIRE;
			BlockState air = Blocks.AIR.defaultBlockState();
			int[] left = { member.number == 2 ? LIMIT * 2 : random.nextInt(6) };
			Set<BlockPos> updated = Collections.newSetFromMap(new IdentityHashMap<>());
			Consumer<BlockPos> blocks = new Consumer<>() {
				@Override
				public void accept(BlockPos pos) {
					seen.add(pos);
					updated.add(pos);
					assertTrue(ContextFields.givesPower(wire));
					assertFalse(ContextFields.isUpdatingNavigations(level));
					ContextFields.setGivesPower(wire, false);
					ContextFields.setUpdatingNavigations(level, true);
					Thread.onSpinWait();
					assertFalse(ContextFields.givesPower(wire));
					ContextFields.setUpdatingNavigations(level, false);
					ContextFields.setGivesPower(wire, true);

					for (int i = member.number == 2 ? 2 : random.nextInt(3); i > 0 && left[0] > 0; i--) {
						left[0]--;
						BlockPos next = pos.offset(random.nextInt(9), 0, i);
						Runnable update = () -> Here.get().neighborUpdater(LIMIT, this).neighborChanged(air, next, Blocks.AIR, null, false);

						if (isCalm || random.nextInt(50) != 0) {
							update.run();
						} else {
							here.callAtRest(() -> { // it joins the chain, and goes on with the numbers of its turn
								assertTrue(here.isAtRest());
								seen.add(random.nextInt());
								scheduleTick(member);
								int before = seen.size();
								update.run();
								assertEquals(before, seen.size(), "its turn has not come yet");
								return null;
							});
						}
					}
				}
			};

			here.neighborUpdater(LIMIT, blocks).neighborChanged(air, new BlockPos(member.area * FAR * 16, 0, 0), Blocks.AIR, null, false);
			if (member.number == 2) assertEquals(LIMIT, updated.size(), "the game leaves out the rest of the chain");
		}

		private void scheduleTick(Member member) {
			long tick = ContextFields.subTickCount(level);
			ContextFields.setSubTickCount(level, tick + 1);
			ticks.get(member.area).add(tick);
		}

		private static double rangeOf(TargetingConditions conditions) {
			try {
				return range.getDouble(conditions);
			} catch (IllegalAccessException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	@Test
	void fourAreasAreLikeFourWorlds() throws ReflectiveOperationException {
		for (boolean isCalm : new boolean[] {true, false}) {
			List<World> single = new ArrayList<>();
			for (int area = 0; area < AREAS; area++) single.add(new World(isCalm).run(AreaForm.ONE, area, area));

			for (AreaForm form : AreaForm.values()) {
				World world = new World(isCalm).run(form, 0, AREAS - 1);
				long lastTick = FIRST_TICK;
				Set<Integer> numbers = new HashSet<>();

				for (int area = 0; area < AREAS; area++) {
					World alone = single.get(area);
					List<Long> ticks = world.ticks.get(area);
					assertEquals(alone.seen.get(area), world.seen.get(area), form + ", area " + area);
					assertEquals(alone.ticks.get(area).size(), ticks.size());
					if (isCalm) assertEquals(alone.ticks.get(area), ticks);
					for (int i = 1; i < ticks.size(); i++) assertTrue(ticks.get(i) > ticks.get(i - 1), "scheduled ticks of one area in their order");
					lastTick = Math.max(lastTick, ticks.getLast());
					for (int number : world.entityNumbers.get(area)) assertTrue(numbers.add(number), "the same number twice");
				}

				assertEquals(lastTick + 1, world.level.tick, "the level goes on behind all of them");
				int spare = world.entities.get();
				assertTrue(numbers.stream().allMatch(number -> number <= spare), "the server gives away other numbers");
				assertTrue(numbers.size() > AREAS * EntityNumbers.BLOCK, "one block was not enough");
			}
		}
	}

	@Test
	void withoutAnAreaTheLevelHasItsOwn() throws ReflectiveOperationException {
		World world = new World(true);
		RandomSource own = world.level.random, same = new LevelRandom(world.level, RandomSource.create(1));
		world.run(AreaForm.THREADS, 0, AREAS - 1);
		assertEquals(same.nextLong(), own.nextLong(), "no turn has used it");
		assertEquals(same.nextGaussian(), own.nextGaussian());
		assertSame(own, LevelRandom.current(world.level));
		assertNotSame(LegacyRandomSource.class, own.getClass());
		assertEquals(5, Here.lootNumbers(world.level, () -> new LegacyRandomSource(1) {
			@Override
			public int nextInt() {
				return 5;
			}
		}).nextInt());
		ContextFields.setRandValue(world.level, 7);
		assertEquals(7, world.level.luck);
		ContextFields.setSubTickCount(world.level, 8);
		assertEquals(8, world.level.tick);
	}

	private record OneBlock(BlockState state) implements BlockGetter {
		@Override
		public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
			return null;
		}

		@Override
		public BlockState getBlockState(BlockPos pos) {
			return state;
		}

		@Override
		public FluidState getFluidState(BlockPos pos) {
			return state.getFluidState();
		}

		@Override
		public int getHeight() {
			return 384;
		}

		@Override
		public int getMinY() {
			return -64;
		}
	}

	/** Places of several areas share the slots of the table. Nobody may ever get the kind of another place. */
	@Test
	void pathTypesStayWithTheirPlaces() throws ReflectiveOperationException, InterruptedException {
		Map<BlockState, PathType> kinds = new HashMap<>();
		kinds.put(Blocks.AIR.defaultBlockState(), PathType.OPEN);
		kinds.put(Blocks.POWDER_SNOW.defaultBlockState(), PathType.POWDER_SNOW);
		kinds.put(Blocks.CACTUS.defaultBlockState(), PathType.DAMAGE_OTHER);
		kinds.put(Blocks.HONEY_BLOCK.defaultBlockState(), PathType.STICKY_HONEY);
		Method bindTags = Holder.Reference.class.getDeclaredMethod("bindTags", Collection.class);
		bindTags.setAccessible(true);
		for (BlockState state : kinds.keySet()) bindTags.invoke(state.getBlock().builtInRegistryHolder(), List.of()); // a data pack would do it

		PathTypeTable table = new PathTypeTable();
		List<Thread> threads = new ArrayList<>();
		List<Throwable> problems = new ArrayList<>();

		for (int area = 0; area < AREAS; area++) {
			BlockPos corner = new BlockPos(area * FAR * 16, 64, 0);
			BlockState[] blocks = new BlockState[32 * 32 * 8];
			RandomSource random = RandomSource.create(area);
			BlockState[] states = kinds.keySet().toArray(BlockState[]::new);
			for (int i = 0; i < blocks.length; i++) blocks[i] = states[random.nextInt(states.length)];

			threads.add(new Thread(() -> {
				for (int i = 0; i < 300_000; i++) {
					int x = random.nextInt(32), y = random.nextInt(8), z = random.nextInt(32), index = (x * 32 + z) * 8 + y;
					BlockPos pos = corner.offset(x, y, z);

					if (random.nextInt(4) == 0) {
						blocks[index] = states[random.nextInt(states.length)];
						table.invalidate(pos);
					}

					PathType type = table.getOrCompute(new OneBlock(blocks[index]), pos);
					assertEquals(kinds.get(blocks[index]), type);
				}
			}));
		}

		for (Thread thread : threads) {
			thread.setUncaughtExceptionHandler((failed, problem) -> {
				synchronized (problems) {
					problems.add(problem);
				}
			});
			thread.start();
		}

		for (Thread thread : threads) thread.join();
		assertEquals(List.of(), problems);
	}
}
