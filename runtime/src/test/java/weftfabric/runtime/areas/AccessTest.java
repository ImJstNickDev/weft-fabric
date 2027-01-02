/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Random;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import weftfabric.runtime.areas.TwoAreas.Member;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * Two areas ask for chunks, which are real objects of the game. There are no mixins in a unit test, so {@link Game} stands for
 * the chunk cache of the final game: an area thread gets to {@link Access} in the same place, and for the server thread it does
 * what Lithium does.
 */
@Timeout(value = 60, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class AccessTest {
	private static final int FAR = TwoAreas.FAR, SIZE = 8;

	static { // before the first stage of a chunk is named
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static final MethodHandle GET_BLOCK_ENTITY = FinalCode.askingWho("getBlockEntity", BlockPos.class);
	private static final int UNWANTED = ChunkLevel.MAX_LEVEL + 1, WANTED = ChunkLevel.byStatus(ChunkStatus.FULL);
	private static final ChunkStatus[] STAGES = {ChunkStatus.FULL, ChunkStatus.FULL, ChunkStatus.FULL, ChunkStatus.FEATURES, ChunkStatus.STRUCTURE_REFERENCES, ChunkStatus.STRUCTURE_STARTS};

	@TempDir
	private Path folder;

	private final TwoAreas areas = new TwoAreas();
	private final Game game = new Game(areas.level);

	/** The chunks of a level, and what the server thread does with a question. */
	private static final class Game implements Access.Chunks {
		private final ServerLevel level;
		/** The game puts another map here whenever something has changed. */
		private volatile Long2ObjectOpenHashMap<TestHolder> visible = new Long2ObjectOpenHashMap<>();
		private final RecentChunks recent = new RecentChunks();
		private final List<String> tickets = new ArrayList<>();
		private final AtomicInteger askedServer = new AtomicInteger();
		private int tick;

		private Game(ServerLevel level) {
			this.level = level;
		}

		private TestHolder put(int x, int z, int ticketLevel, @Nullable ChunkStatus stage) {
			TestHolder holder = new TestHolder(x, z, ticketLevel, stage);
			Long2ObjectOpenHashMap<TestHolder> changed = visible.clone();
			changed.put(ChunkPos.asLong(x, z), holder);
			visible = changed;
			recent.clear();
			return holder;
		}

		private void remove(int x, int z) {
			Long2ObjectOpenHashMap<TestHolder> changed = visible.clone();
			changed.remove(ChunkPos.asLong(x, z));
			visible = changed;
			recent.clear();
		}

		private void endTick() {
			tick++;
			tickets.clear();
			recent.clear();
		}

		private @Nullable ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create) {
			return Access.isArea() ? Access.chunk(this, x, z, status, create) : weft$ask(x, z, status, create);
		}

		private @Nullable LevelChunk getChunkNow(int x, int z) {
			if (Access.isArea()) return Access.chunkNow(this, x, z);
			TestHolder holder = visible.get(ChunkPos.asLong(x, z));
			return holder == null ? null : (LevelChunk) holder.getChunkIfPresent(ChunkStatus.FULL);
		}

		private CompletableFuture<ChunkAccess> getChunkFuture(int x, int z, ChunkStatus status, boolean create) {
			Supplier<CompletableFuture<ChunkAccess>> question = () -> CompletableFuture.completedFuture(weft$ask(x, z, status, create));
			return Access.isArea() ? Access.chunkLater(this, x, z, question) : question.get();
		}

		@Override
		public @Nullable ChunkAccess weft$ask(int x, int z, ChunkStatus status, boolean create) {
			assertFalse(Access.isArea());
			askedServer.incrementAndGet();
			ChunkAccess known = recent.get(x, z, status);
			if (known != null) return known;

			int ticketLevel = ChunkLevel.byStatus(status);
			TestHolder holder = visible.get(ChunkPos.asLong(x, z));

			if (holder == null || holder.getTicketLevel() > ticketLevel) {
				if (!create) return null;

				holder = put(x, z, ticketLevel, null);
				holder.weft$isAskedFirst(tick);
				weft$giveTicket(x, z, ticketLevel);
			} else if (create && holder.weft$isAskedFirst(tick)) {
				weft$giveTicket(x, z, ticketLevel);
			}

			if (holder.getChunkIfPresent(status) == null) { // the server thread waits, and then it is there
				assertTrue(Here.get() == null || Here.get().isAtRest() || !Access.isArea());
				holder.reach(status);
			}

			ChunkAccess chunk = holder.getChunkIfPresent(status);
			recent.add(x, z, status, chunk);
			return chunk;
		}

		@Override
		public ServerLevel weft$level() {
			return level;
		}

		@Override
		public @Nullable ChunkHolder weft$holder(long chunk) {
			return visible.get(chunk);
		}

		@Override
		public boolean weft$isAskedFirst(ChunkHolder holder) {
			return ((TestHolder) holder).weft$isAskedFirst(tick);
		}

		@Override
		public void weft$giveTicket(int x, int z, int ticketLevel) {
			assertFalse(Access.isArea());
			tickets.add(x + " " + z + " " + ticketLevel);
		}
	}

	/** What the level itself asks for a chunk. Nobody calls the constructor. */
	private static final class Cache extends ServerChunkCache {
		private Game game;

		private Cache() {
			super(null, null, null, null, null, null, 0, 0, false, null, null);
		}

		@Override
		public @Nullable ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean create) {
			return game.getChunk(x, z, status, create);
		}
	}

	/** A real one, but the work is done by hand. */
	private static final class TestHolder extends ChunkHolder implements Access.Holder {
		private final LevelChunk chunk = Hollow.make(LevelChunk.class);
		private int reached = -1;
		private long lastQuestion = -1;

		private TestHolder(int x, int z, int ticketLevel, @Nullable ChunkStatus stage) {
			super(new ChunkPos(x, z), ticketLevel, LevelHeightAccessor.create(0, 16), null, (pos, queued, now, changed) -> { }, null);
			updateHighestAllowedStatus(null);
			if (stage != null) reach(stage);
		}

		private void reach(ChunkStatus stage) {
			while (reached < stage.getIndex()) Hollow.complete(this, ChunkStatus.getStatusList().get(++reached), chunk);
		}

		@Override
		public boolean weft$isAskedFirst(long tick) {
			if (lastQuestion == tick) return false;
			lastQuestion = tick;
			return true;
		}
	}

	@BeforeEach
	void makeLand() {
		Guard.start(folder.resolve("stopped.txt"));

		for (int start : new int[] {0, FAR}) {
			for (int i = 0; i < SIZE * SIZE; i++) {
				game.put(start + i % SIZE, i / SIZE, WANTED, ChunkStatus.FULL);
				areas.land.join(start + i % SIZE, i / SIZE, null);
			}
		}
	}

	/** In every area some chunks are still on their way, some will not come that far, and some are missing. */
	private void makeHoles() {
		game.visible = new Long2ObjectOpenHashMap<>();

		for (int start : new int[] {0, FAR}) {
			for (int i = 0; i < SIZE * SIZE; i++) {
				int x = start + i % SIZE, z = i / SIZE;

				switch (i % 13) {
				case 1 -> { }
				case 2 -> game.put(x, z, WANTED, null);
				case 3 -> game.put(x, z, WANTED + 2, ChunkStatus.STRUCTURE_REFERENCES);
				default -> game.put(x, z, WANTED, ChunkStatus.FULL);
				}
			}
		}
	}

	@AfterEach
	void forgetFaults() {
		Guard.start(folder.resolve("other.txt"));
		assertFalse(Guard.isStopped());
	}

	/** What a turn has got. Every chunk is another object, so its place says it all. */
	private static String describe(@Nullable ChunkAccess chunk, Game game, int x, int z) {
		return chunk == null ? "-" : chunk == game.visible.get(ChunkPos.asLong(x, z)).chunk ? x + " " + z : "another chunk";
	}

	/** Each turn asks the same whoever runs it. Around the land there is nothing, and who insists on it gets it loaded. */
	private String ask(Member member, boolean alwaysCreate) {
		Random luck = new Random(member.number());
		StringBuilder answers = new StringBuilder();

		for (int i = 0; i < 40; i++) {
			int x = member.chunkX() + luck.nextInt(SIZE + 1), z = luck.nextInt(SIZE + 1);
			ChunkStatus stage = STAGES[luck.nextInt(STAGES.length)];
			boolean create = alwaysCreate || luck.nextInt(4) == 0;
			ChunkAccess chunk = switch (luck.nextInt(20)) {
			case 0 -> game.getChunkFuture(x, z, stage, create).join();
			case 1, 2, 3, 4 -> game.getChunkNow(x, z);
			default -> game.getChunk(x, z, stage, create);
			};
			answers.append(describe(chunk, game, x, z)).append(", ");
		}

		return answers.toString();
	}

	private List<String> askAll(@Nullable AreaForm form, boolean alwaysCreate, TreeSet<String> tickets) {
		String[] answers = new String[60];
		makeHoles();
		game.endTick();

		if (form == null) {
			for (int i = 0; i < answers.length; i++) answers[i] = ask(new Member(i % 2 * FAR, i), alwaysCreate);
		} else {
			areas.run(form, answers.length, member -> answers[member.number()] = ask(member, alwaysCreate));
		}

		tickets.addAll(game.tickets);
		assertEquals(tickets.size(), game.tickets.size(), "one for every chunk");
		assertFalse(Guard.isStopped());
		return Arrays.asList(answers);
	}

	@Test
	void everybodyGetsTheSameAnswersAndLeavesTheSameTickets() {
		TreeSet<String> tickets = new TreeSet<>();
		List<String> answers = askAll(null, true, tickets);
		assertTrue(tickets.size() > SIZE * SIZE);

		for (AreaForm form : AreaForm.values()) {
			for (int i = 0; i < 20; i++) {
				TreeSet<String> ours = new TreeSet<>();
				assertEquals(answers, askAll(form, true, ours), form.toString());
				assertEquals(tickets, ours, form.toString());
			}
		}
	}

	/** Without a ticket a question only sees what is there. */
	@Test
	void everybodyMissesTheSameChunks() {
		List<String> answers = askAll(null, false, new TreeSet<>());
		assertTrue(answers.toString().contains("-, "));

		for (AreaForm form : AreaForm.values()) {
			for (int i = 0; i < 20; i++) {
				assertEquals(answers, askAll(form, false, new TreeSet<>()), form.toString());
			}
		}
	}

	@Test
	void aChunkThatIsThereNeedsNobody() {
		areas.runOnAreaThreads(member -> {
			TestHolder holder = game.visible.get(ChunkPos.asLong(member.chunkX(), 0));
			assertSame(holder.chunk, game.getChunk(member.chunkX(), 0, ChunkStatus.FULL, true));
			assertSame(holder.chunk, game.getChunk(member.chunkX(), 0, ChunkStatus.FULL, false));
			assertSame(holder.chunk, game.getChunk(member.chunkX(), 0, ChunkStatus.BIOMES, true), "a complete chunk also answers for the stages before");
			assertSame(holder.chunk, game.getChunkNow(member.chunkX(), 0));
			assertNull(game.getChunk(member.chunkX() - 20, 0, ChunkStatus.FULL, false));
			assertNull(game.getChunkNow(member.chunkX() - 20, 0));
		});

		assertEquals(0, game.askedServer.get());
	}

	@Test
	void aChunkThatIsNotWantedAnyMoreIsNotThere() {
		game.put(1, 1, UNWANTED, ChunkStatus.FULL);

		areas.runOnAreaThreads(member -> {
			if (member.number() == 0) assertNull(game.getChunk(1, 1, ChunkStatus.FULL, false));
		});

		assertEquals(0, game.askedServer.get());
	}

	@Test
	void theServerThreadLoadsWhatIsMissing() {
		for (AreaForm form : List.of(AreaForm.HAND, AreaForm.THREADS)) {
			int z = -form.ordinal();

			areas.run(form, 2, member -> {
				assertNotNull(game.getChunk(member.chunkX(), z, ChunkStatus.FULL, true));
				assertFalse(Here.get().isAtRest());
			});

			assertEquals(List.of("0 " + z + " " + WANTED, FAR + " " + z + " " + WANTED), game.tickets, "in the order of the areas");
			assertFalse(Guard.isStopped());
			game.endTick();
		}

		assertEquals(4, game.askedServer.get());
	}

	/** In vanilla the server thread waits for a chunk that is on its way, also if the question is only whether it is there. */
	@Test
	void aTurnWaitsForAChunkThatIsOnItsWay() {
		game.put(1, 1, WANTED, ChunkStatus.BIOMES);

		areas.run(AreaForm.THREADS, 2, member -> {
			if (member.number() != 0) return;
			assertNull(game.getChunkNow(1, 1), "this one never waits");
			assertNotNull(game.getChunk(1, 1, ChunkStatus.FULL, false));
		});

		assertEquals(1, game.askedServer.get());
		assertTrue(game.tickets.isEmpty());
	}

	@Test
	void oneTicketForEveryChunkAndTick() {
		for (int tick = 0; tick < 3; tick++) {
			areas.run(AreaForm.THREADS, 40, member -> {
				for (int x = 0; x < 6; x++) assertNotNull(game.getChunk(member.chunkX() + x, 0, ChunkStatus.FULL, false));
				for (int z = 0; z < 6; z++) assertNotNull(game.getChunk(member.chunkX(), z, ChunkStatus.FULL, true));
			});

			assertEquals(12, game.tickets.size());
			assertEquals(12, new TreeSet<>(game.tickets).size());
			game.endTick();
		}
	}

	@Test
	void atRestChunksMayLeave() {
		areas.runOnAreaThreads(member -> {
			int x = member.chunkX();
			assertNotNull(game.getChunk(x, 0, ChunkStatus.FULL, true));
			Here.get().callAtRest(() -> {
				game.remove(0, 0);
				game.remove(FAR, 0);
				return null;
			});
			assertNull(game.getChunk(x, 0, ChunkStatus.FULL, false));
			assertNull(game.getChunkNow(x, 0));
			Here.get().callAtRest(() -> game.put(x, 0, WANTED, ChunkStatus.FULL));
		});
	}

	@Test
	void afterTheLoopNobodyHoldsAChunk() {
		Here[] contexts = new Here[2];

		areas.run(AreaForm.THREADS, 2, member -> {
			Here here = Here.get();
			contexts[member.number()] = here;
			assertSame(game.getChunk(member.chunkX(), 0, ChunkStatus.FULL, true), here.recentChunks.get(member.chunkX(), 0, ChunkStatus.FULL));
		});

		for (int i = 0; i < 2; i++) assertNull(contexts[i].recentChunks.get(i * FAR, 0, ChunkStatus.FULL));
	}

	/** A mob may remember a player who was teleported, and looks for the ground below him. */
	@Test
	void anotherAreaIsReadOnlyWhenItStands() {
		for (AreaForm form : List.of(AreaForm.HAND, AreaForm.THREADS)) {
			for (boolean now : new boolean[] {false, true}) {
				AtomicInteger running = new AtomicInteger(), turns = new AtomicInteger();
				int calls = game.askedServer.get();

				areas.run(form, 20, member -> {
					running.incrementAndGet();
					turns.incrementAndGet();

					for (int z = 0; member.number() == 4 && z < SIZE; z++) {
						ChunkAccess chunk = now ? game.getChunkNow(FAR, z) : game.getChunk(FAR, z, ChunkStatus.FULL, true);
						assertEquals(1, running.get(), "all others stand until the turn is over");
						assertSame(game.visible.get(ChunkPos.asLong(FAR, z)).chunk, chunk);
					}

					assertEquals(member.number() == 4, Here.get().staysAlone());
					running.decrementAndGet();
				});

				assertEquals(20, turns.get());
				assertEquals(now ? 0 : 1, game.askedServer.get() - calls, "it stops the others only once");
				assertFalse(Guard.isStopped());
			}
		}
	}

	/** Mobs that spawn ask for structures up to eight chunks away, and a zombie villager asks for the biome before it has a place. */
	@Test
	void structuresAndBiomesMayBeReadFromEverywhere() {
		areas.runOnAreaThreads(member -> {
			for (int i = 0; i < 100; i++) {
				for (int x : new int[] {0, FAR}) {
					assertNotNull(game.getChunk(x, 0, ChunkStatus.STRUCTURE_STARTS, true));
					assertNotNull(game.getChunk(x, 0, ChunkStatus.STRUCTURE_REFERENCES, true));
					assertNotNull(game.getChunk(x, 0, ChunkStatus.BIOMES, false));
					assertNotNull(Access.chunkNow(game, x, 0, true));
				}
			}
		});

		assertFalse(Guard.isStopped());
		assertEquals(0, game.askedServer.get());
		assertEquals(2, game.tickets.size());
	}

	@Test
	void anotherLevelIsNeverOwnLand() {
		Game other = new Game(Hollow.level("there"));
		other.put(0, 0, WANTED, ChunkStatus.FULL);

		areas.run(AreaForm.HAND, 2, member -> {
			if (member.number() != 0) return;
			assertNotNull(game.getChunk(0, 0, ChunkStatus.FULL, true));
			assertNull(other.getChunk(1, 0, ChunkStatus.FULL, false), "the one of the own level does not count");
		});

		assertFalse(Guard.isStopped());

		areas.run(AreaForm.HAND, 2, member -> {
			if (member.number() == 0) assertSame(other.visible.get(0L).chunk, other.getChunk(0, 0, ChunkStatus.FULL, true));
		});

		assertEquals(1, other.askedServer.get(), "all others stand");
	}

	@Test
	void aTurnAsksLikeTheServerThread() {
		Thread server = Thread.currentThread();
		areas.runOnAreaThreads(member -> assertSame(server, Access.asking(null)));
		assertSame(server, Access.asking(null));
		assertFalse(Access.isArea());
	}

	/** Real code of the game, with and without our change. */
	@Test
	void aTurnGetsTheBlockEntity() {
		BlockEntity[] chests = {Hollow.make(ChestBlockEntity.class), Hollow.make(ChestBlockEntity.class)};
		BlockPos[] places = {new BlockPos(3, 5, 7), new BlockPos(FAR * 16 + 3, 5, 7)};
		Cache cache = Hollow.make(Cache.class);
		cache.game = game;
		Hollow.set(areas.level, "chunkSource", cache);
		Hollow.set(areas.level, "thread", Thread.currentThread());
		Hollow.set(areas.level, "dimensionTypeRegistration", Holder.direct(new DimensionType(OptionalLong.empty(), true, false, false, true, 1, true, false, 0, 16, 16,
				BlockTags.INFINIBURN_OVERWORLD, BuiltinDimensionTypes.OVERWORLD_EFFECTS, 0, Optional.empty(), new DimensionType.MonsterSettings(false, false, ConstantInt.ZERO, 0))));
		for (int i = 0; i < 2; i++) Hollow.set(game.visible.get(ChunkPos.asLong(places[i])).chunk, "blockEntities", Map.of(places[i], chests[i]));

		areas.runOnAreaThreads(member -> {
			assertNull(areas.level.getBlockEntity(places[member.number()]), "what the game says to other threads");
			assertSame(chests[member.number()], getBlockEntity(places[member.number()]));
			assertNull(getBlockEntity(places[member.number()].atY(20)), "above the world");
		});

		assertSame(chests[0], getBlockEntity(places[0]));
		assertFalse(Guard.isStopped());

		areas.run(AreaForm.THREADS, 2, member -> {
			if (member.number() == 0) assertSame(chests[1], getBlockEntity(places[1]), "also in another area");
		});

		assertFalse(Guard.isStopped());
	}

	private @Nullable BlockEntity getBlockEntity(BlockPos pos) {
		try {
			return (BlockEntity) GET_BLOCK_ENTITY.invoke((Level) areas.level, pos);
		} catch (Throwable e) {
			throw new AssertionError(e);
		}
	}
}
