/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.SideBySide;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

class BlockEntityMarksTest {
	private static final TickingBlockEntity SLEEP = new Fixed(null, false);
	private static final TickingBlockEntity END = new Fixed(BlockPos.ZERO, true);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private record Fixed(@Nullable BlockPos getPos, boolean isRemoved) implements TickingBlockEntity {
		@Override
		public void tick() { }

		@Override
		public String getType() {
			return "fixed";
		}
	}

	/** A block entity with its entry in the list. */
	private static final class Block implements Marked, QuietTicker, Quiet {
		private final World world;
		private final int id;
		private final BlockPos pos;
		private final boolean isSculk;
		private boolean hasVibration;
		private TickingBlockEntity ticker;
		private BlockEntityMarks marks;
		private long number;
		private Marked entry;

		Block(World world, int id, int chunk, boolean isSculk) {
			this.world = world;
			this.id = id;
			this.pos = new BlockPos(chunk * 16, 0, 0);
			this.isSculk = isSculk;
			this.ticker = new Turn(this);
		}

		void rebind(TickingBlockEntity other) {
			ticker = other;
			weft$lookAgain();
		}

		void vibrate() {
			hasVibration = true;
			if (entry != null) entry.weft$lookAgain();
		}

		@Override
		public TickingBlockEntity weft$ticker() {
			return ticker;
		}

		@Override
		public long weft$number() {
			return number;
		}

		@Override
		public void weft$setPlace(BlockEntityMarks marks, long number) {
			this.marks = marks;
			this.number = number;
		}

		@Override
		public void weft$lookAgain() {
			if (marks != null) marks.lookAgain(this);
		}

		@Override
		public @Nullable Quiet weft$quiet() {
			return isSculk ? this : null;
		}

		@Override
		public boolean weft$hasNothingToDo() {
			return !hasVibration;
		}

		@Override
		public void weft$setEntry(Marked entry) {
			this.entry = entry;
		}

		@Override
		public void tick() {
			ticker.tick();
		}

		@Override
		public boolean isRemoved() {
			return ticker.isRemoved();
		}

		@Override
		public BlockPos getPos() {
			return ticker.getPos();
		}

		@Override
		public String getType() {
			return ticker.getType();
		}
	}

	private record Turn(Block block) implements TickingBlockEntity, QuietTicker {
		@Override
		public void tick() {
			if (block.isSculk && !block.hasVibration) return;
			block.hasVibration = false;
			block.world.turn(block);
		}

		@Override
		public boolean isRemoved() {
			return false;
		}

		@Override
		public BlockPos getPos() {
			return block.pos;
		}

		@Override
		public String getType() {
			return "block " + block.id;
		}

		@Override
		public @Nullable Quiet weft$quiet() {
			return block.weft$quiet();
		}
	}

	/** Follows the loop of the game, with its own iterator or with ours. What happens depends only on the seed and on the turns. */
	private static final class World {
		private final Random random;
		private final List<TickingBlockEntity> list = new ArrayList<>();
		private final List<TickingBlockEntity> pending = new ArrayList<>();
		private final List<Block> all = new ArrayList<>();
		private final LongOpenHashSet tickingChunks = new LongOpenHashSet();
		private final List<Integer> turns = new ArrayList<>();
		private final @Nullable BlockEntityMarks marks;
		private int visits;

		World(long seed, boolean isMarked, @Nullable Verify verify) {
			random = new Random(seed);
			marks = isMarked ? new BlockEntityMarks(list, tickingChunks::contains, verify) : null;
			for (int chunk = 1; chunk < 5; chunk++) tickingChunks.add(ChunkPos.asLong(chunk, 0));
		}

		Block add(int chunk, boolean isSculk, List<TickingBlockEntity> target) {
			Block block = new Block(this, all.size(), chunk, isSculk);
			all.add(block);
			target.add(block);
			return block;
		}

		void turn(Block block) {
			turns.add(block.id);
			if (random.nextInt(3) == 0) block.rebind(SLEEP);
			if (random.nextInt(3) == 0) change(pending);
		}

		void change(List<TickingBlockEntity> target) {
			Block other = all.get(random.nextInt(all.size()));

			switch (random.nextInt(8)) {
			case 0 -> add(1 + random.nextInt(8), random.nextInt(3) == 0, target);
			case 1 -> other.rebind(END);
			case 2 -> {
				long chunk = ChunkPos.asLong(1 + random.nextInt(8), 0);
				if (!tickingChunks.remove(chunk)) tickingChunks.add(chunk);
			}
			case 3, 4 -> other.vibrate();
			default -> {
				if (other.ticker == SLEEP) other.rebind(new Turn(other));
			}
			}
		}

		void tick(boolean isRunning) {
			list.addAll(pending);
			pending.clear();
			Iterator<TickingBlockEntity> iterator = marks == null ? list.iterator() : marks.walk();

			while (iterator.hasNext()) {
				TickingBlockEntity ticker = iterator.next();
				visits++;

				if (ticker.isRemoved()) {
					iterator.remove();
				} else if (isRunning && ticker.getPos() != null && tickingChunks.contains(ChunkPos.asLong(ticker.getPos()))) {
					ticker.tick();
				}
			}
		}

		List<String> ids() {
			return list.stream().map(ticker -> ticker.getType() + "#" + ((Block) ticker).id).toList();
		}
	}

	@Test
	void givesTheSameTurnsAsTheGame() {
		Verify verify = Verify.of("block-entity-marks-test");

		for (int seed = 0; seed < 200; seed++) {
			World game = new World(seed, false, null);
			World ours = new World(seed, true, null);
			World verified = new World(seed, true, verify);

			for (World world : List.of(game, ours, verified)) {
				for (int i = 0; i < 150; i++) world.add(1 + i / 20, i % 4 == 0, world.list);

				for (int tick = 0; tick < 60; tick++) {
					for (int i = 0; i < 10; i++) world.change(world.list);
					world.tick(tick % 7 != 0);
				}
			}

			assertTrue(game.turns.size() > 500, "not much has happened");
			assertEquals(game.turns, ours.turns, "seed " + seed);
			assertEquals(game.ids(), ours.ids(), "seed " + seed);
			assertEquals(game.turns, verified.turns, "seed " + seed);
			assertEquals(game.visits, verified.visits, "verify mode visits all");
			assertTrue(ours.visits < game.visits * 2 / 3, ours.visits + " of " + game.visits);
		}

		assertTrue(verify.toString().endsWith(" 0 different"), verify.toString());
	}

	@Test
	void wakesALaterOneInTheSameTickAndAnEarlierOneInTheNext() {
		List<String> turns = new ArrayList<>();
		World world = new World(0, true, null);
		Block early = world.add(1, false, world.list);
		Block waker = world.add(1, false, world.list);
		Block late = world.add(1, false, world.list);
		early.rebind(SLEEP);
		late.rebind(SLEEP);
		waker.rebind(turn(waker.pos, () -> {
			turns.add("waker");
			early.rebind(turn(early.pos, () -> turns.add("early")));
			late.rebind(turn(late.pos, () -> turns.add("late")));
		}));
		world.tick(true);
		assertEquals(List.of("waker", "late"), turns);
		world.tick(true);
		assertEquals(List.of("waker", "late", "early", "waker", "late"), turns);
	}

	@Test
	void verifyModeFindsAMissingCall() {
		Verify verify = Verify.of("block-entity-marks-missing-call");
		World world = new World(0, true, verify);
		Block sensor = world.add(1, true, world.list);
		world.tick(true);
		world.tick(true);
		assertTrue(verify.toString().endsWith(" 1 compared, 0 different"), verify.toString());
		sensor.hasVibration = true; // without telling anybody
		world.tick(true);
		assertTrue(verify.toString().endsWith(" 2 compared, 1 different"), verify.toString());
	}

	private static TickingBlockEntity turn(BlockPos pos, Runnable action) {
		return new TickingBlockEntity() {
			@Override
			public void tick() {
				action.run();
			}

			@Override
			public boolean isRemoved() {
				return false;
			}

			@Override
			public BlockPos getPos() {
				return pos;
			}

			@Override
			public String getType() {
				return "turn";
			}
		};
	}

	/** Entities of several areas wake and change block entities side by side. */
	@Test
	@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void areasOnSeveralThreadsWakeTheSame() {
		for (int seed = 0; seed < 5; seed++) {
			List<Integer> expected = turnsAfterAreas(seed, false);
			assertEquals(expected, turnsAfterAreas(seed, true));
			assertTrue(expected.size() > 1000, "not much has happened");
		}
	}

	private static List<Integer> turnsAfterAreas(int seed, boolean onThreads) {
		int areas = 4;
		World world = new World(seed, true, null);
		for (int i = 0; i < 400; i++) world.add(1 + i % 8, i % 3 == 0, world.list);
		SideBySide level = new SideBySide(areas, onThreads);
		List<Random> luck = new ArrayList<>();
		for (int area = 0; area < areas; area++) luck.add(new Random(seed * 10 + area));

		for (int tick = 0; tick < 60; tick++) {
			List<List<Runnable>> turns = new ArrayList<>();

			for (int area = 0; area < areas; area++) {
				Random random = luck.get(area);
				int first = area;

				turns.add(Collections.nCopies(50, () -> {
					Block block = world.all.get(random.nextInt(100) * areas + first); // neighbours in the list belong to different areas

					switch (random.nextInt(4)) {
					case 0 -> block.rebind(SLEEP);
					case 1 -> block.vibrate();
					default -> {
						if (block.ticker == SLEEP) block.rebind(new Turn(block));
					}
					}
				}));
			}

			world.tick(true);
			level.run(turns);
		}

		world.tick(true);
		return world.turns;
	}
}
