/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSortedSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;

import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.waypoints.ServerWaypointManager;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.debug.LevelDebugSynchronizers;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.TicketStorage;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntityPersistentStorage;
import net.minecraft.world.level.entity.EntitySection;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.level.entity.LevelCallback;
import net.minecraft.world.level.entity.LevelEntityGetterAdapter;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.ticks.LevelTicks;

/**
 * A level made of the real classes of the game, but without chunks, players or a server behind it: only the tables that a turn
 * touches. Mixins and locks of ours do not work in unit tests, so the protections are put in by hand, each in the same place and
 * with the same call as in the game.
 */
final class HollowLevel {
	/** What keeps the tables whole while areas run. A test can leave one of them out. */
	enum Protection {
		TURNS, ALL_ENTITIES, SECTIONS, SECTION_IDS, TRACKERS,
		BLOCK_EVENTS, TICKERS, NEXT_TICKS, CHANGED_CHUNKS, UNSAVED_CHUNKS, TICKETS, TASKS,
		KNOWN_UUIDS, WALKING, CRITERIA, SCORES, TEAMS, MEMBERS,
		POINTS;

		static final Set<Protection> ALL = EnumSet.allOf(Protection.class);
		static final Set<Protection> NONE = EnumSet.noneOf(Protection.class);

		static Set<Protection> allBut(Protection missing) {
			return EnumSet.complementOf(EnumSet.of(missing));
		}
	}

	private static final sun.misc.Unsafe UNSAFE;
	/** Nothing is ever read from there. */
	private static final Path FOLDER = Path.of("poi");
	private static final RegionStorageInfo INFO = new RegionStorageInfo("test", Level.OVERWORLD, "poi");
	private static final LevelHeightAccessor HEIGHT = LevelHeightAccessor.create(-64, 384);

	static {
		try {
			Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			field.setAccessible(true);
			UNSAFE = (sun.misc.Unsafe) field.get(null);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	private final Set<Protection> protections;
	final ServerLevel level = empty(ServerLevel.class);
	final ChunkMap chunks = empty(ChunkMap.class);
	final ServerChunkCache chunkSource = empty(ServerChunkCache.class);
	final PersistentEntitySectionManager<Entity> entities;
	final LevelTicks<Block> ticks = new LevelTicks<>(chunk -> true);
	final TicketStorage tickets;
	final Tasks tasks;
	final PoiManager points;
	final PlayerTrigger trigger = new PlayerTrigger();
	final ServerScoreboard scoreboard;
	final Objective objective;
	final List<PlayerTeam> teams = new ArrayList<>();

	HollowLevel(Set<Protection> protections) {
		this.protections = protections;
		DedicatedServer server = empty(DedicatedServer.class);
		DedicatedPlayerList players = empty(DedicatedPlayerList.class);
		set(players, "players", new ArrayList<>());
		set(server, "playerList", players);
		scoreboard = new ServerScoreboard(server);
		set(server, "scoreboard", scoreboard);
		objective = scoreboard.addObjective("points", ObjectiveCriteria.DUMMY, Component.literal("points"), ObjectiveCriteria.RenderType.INTEGER, false, null);

		set(chunkSource, "chunkMap", chunks);
		set(chunkSource, "chunkHoldersToBroadcast", new ReferenceOpenHashSet<>());
		set(chunks, "level", level);
		set(chunks, "entityMap", new Int2ObjectOpenHashMap<>());
		set(chunks, "chunksToEagerlySave", new LongLinkedOpenHashSet());

		set(level, "server", server);
		set(level, "chunkSource", chunkSource);
		set(level, "dimension", Level.OVERWORLD);
		set(level, "players", new ArrayList<>());
		set(level, "navigatingMobs", new ObjectOpenHashSet<Mob>());
		set(level, "waypointManager", new ServerWaypointManager());
		set(level, "debugSynchronizers", new LevelDebugSynchronizers(level));
		set(level, "entityTickList", new EntityTickList());
		set(level, "blockEvents", new ObjectLinkedOpenHashSet<>());
		set(level, "blockEntityTickers", new ArrayList<>());

		entities = new PersistentEntitySectionManager<>(Entity.class, callbacks(level), new EmptyStorage());
		tickets = protections.contains(Protection.TICKETS) ? new NotedTickets() : new TicketStorage();
		tasks = protections.contains(Protection.TASKS) ? new NotedTasks() : new Tasks();
		points = protections.contains(Protection.POINTS) ? new SharedPoints() : new PoiManager(INFO, FOLDER, DataFixers.getDataFixer(), false, RegistryAccess.EMPTY, null, HEIGHT);
		for (int i = 0; i < 3; i++) teams.add(scoreboard.addPlayerTeam("team " + i));
		protect();
	}

	private void protect() {
		EntitySectionStorage<Entity> sections = sections();
		protect(Protection.SECTIONS, sections, "sections", (Long2ObjectMap<EntitySection<Entity>> table) -> new SectionTable<>(table));
		protect(Protection.SECTION_IDS, sections, "sectionIds", (LongSortedSet table) -> new SectionIds(table));
		protect(Protection.TRACKERS, chunks, "entityMap", (Int2ObjectMap<Object> table) -> new TrackerTable<>(table));

		protect(Protection.BLOCK_EVENTS, level, "blockEvents", (ObjectLinkedOpenHashSet<BlockEventData> table) -> new WorkLists.Events<>(table));
		protect(Protection.TICKERS, level, "blockEntityTickers", (List<TickingBlockEntity> table) -> new WorkLists.Tickers<>(table));
		protect(Protection.NEXT_TICKS, ticks, "nextTickForContainer", (Long2LongMap table) -> new WorkLists.NextTicks(table));
		protect(Protection.CHANGED_CHUNKS, chunkSource, "chunkHoldersToBroadcast", (Set<ChunkHolder> table) -> new WorkLists.ChangedChunks<>(table));
		protect(Protection.UNSAVED_CHUNKS, chunks, "chunksToEagerlySave", (LongSet table) -> new WorkLists.UnsavedChunks(table));

		protect(Protection.KNOWN_UUIDS, entities, "knownUuids", (Set<UUID> table) -> SharedTables.sharedSet(table));
		protect(Protection.WALKING, level, "navigatingMobs", (Set<Mob> table) -> new NavigatingMobs<>(table, mob -> mob));
		protect(Protection.CRITERIA, trigger, "players", (Map<PlayerAdvancements, Object> table) -> new ConcurrentHashMap<>(table));
		protect(Protection.SCORES, scoreboard, "playerScores", (Map<String, Object> table) -> Collections.synchronizedMap(table));
		protect(Protection.TEAMS, scoreboard, "teamsByPlayer", (Object2ObjectMap<String, PlayerTeam> table) -> new SharedTables.Teams<>(table));
		for (PlayerTeam team : teams) protect(Protection.MEMBERS, team, "players", (Set<String> table) -> SharedTables.sharedSet(table));

		if (protections.contains(Protection.TURNS)) {
			EntityTickList ticking = new TickingEntities();
			set(ticking, "active", new OnlyAtRest<>());
			set(level, "entityTickList", ticking);
		}

		if (protections.contains(Protection.ALL_ENTITIES)) {
			EntityLookup<Entity> lookup = new AllEntities<>();
			set(lookup, "byId", new OnlyAtRest<>());
			set(entities, "visibleEntityStorage", lookup);
			set(entities, "entityGetter", new LevelEntityGetterAdapter<>(lookup, sections));
		}
	}

	private <T> void protect(Protection protection, Object owner, String field, UnaryOperator<T> safe) {
		if (protections.contains(protection)) set(owner, field, safe.apply(get(owner, field)));
	}

	EntitySectionStorage<Entity> sections() {
		return get(entities, "sectionStorage");
	}

	Long2ObjectMap<EntitySection<Entity>> sectionTable() {
		return get(sections(), "sections");
	}

	LongSortedSet sectionIds() {
		return get(sections(), "sectionIds");
	}

	EntityLookup<Entity> lookup() {
		return get(entities, "visibleEntityStorage");
	}

	Int2ObjectMap<Object> trackers() {
		return get(chunks, "entityMap");
	}

	EntityTickList ticking() {
		return get(level, "entityTickList");
	}

	Set<UUID> knownUuids() {
		return get(entities, "knownUuids");
	}

	Set<Mob> navigatingMobs() {
		return get(level, "navigatingMobs");
	}

	Set<BlockEventData> blockEvents() {
		return get(level, "blockEvents");
	}

	List<TickingBlockEntity> tickers() {
		return get(level, "blockEntityTickers");
	}

	LongSet unsavedChunks() {
		return get(chunks, "chunksToEagerlySave");
	}

	Set<ChunkHolder> changedChunks() {
		return get(chunkSource, "chunkHoldersToBroadcast");
	}

	Map<PlayerAdvancements, Set<?>> criteria() {
		return get(trigger, "players");
	}

	Map<String, ?> scores() {
		return get(scoreboard, "playerScores");
	}

	/** Threads that count at the same time lose some. That happens more often than that they lose an entry. */
	List<Integer> sizes() {
		Map<?, ?> chunksWithTickets = get(tickets, "tickets"), chunksWithTicks = get(ticks, "nextTickForContainer");
		List<Integer> sizes = new ArrayList<>(List.of(knownUuids().size(), criteria().size(), scores().size(), unsavedChunks().size(), changedChunks().size(), chunksWithTickets.size(), chunksWithTicks.size()));
		for (PlayerTeam team : teams) sizes.add(team.getPlayers().size());
		return sizes;
	}

	/** As if the points of interest of these chunks had been read from a file with nothing in it. */
	void openPoints(int chunkX, int chunkZ) {
		Long2ObjectMap<Optional<?>> table = get(points, "storage");
		for (int y = HEIGHT.getMinSectionY(); y <= HEIGHT.getMaxSectionY(); y++) table.put(SectionPos.asLong(chunkX, y, chunkZ), Optional.empty());
	}

	/** The files of a new world. */
	private static final class EmptyStorage implements EntityPersistentStorage<Entity> {
		@Override
		public CompletableFuture<ChunkEntities<Entity>> loadEntities(ChunkPos chunk) {
			return CompletableFuture.completedFuture(new ChunkEntities<>(chunk, List.of()));
		}

		@Override
		public void storeEntities(ChunkEntities<Entity> entities) { }

		@Override
		public void flush(boolean all) { }
	}

	/** Whoever listens to the tables of the game, for example an index of ours, must never hear anything in a round. */
	private static final class OnlyAtRest<V> extends Int2ObjectLinkedOpenHashMap<V> {
		@Override
		public V put(int entity, V value) {
			requireRest();
			return super.put(entity, value);
		}

		@Override
		public V remove(int entity) {
			requireRest();
			return super.remove(entity);
		}

		private static void requireRest() {
			if (Notes.ofTurn() != null || Thread.currentThread() instanceof AreaThread) throw new IllegalStateException("a table is changed in the middle of a round");
		}
	}

	/** What {@code TablesTicketMixin} does. */
	private static final class NotedTickets extends TicketStorage {
		@Override
		public boolean addTicket(long chunk, Ticket ticket) {
			return Notes.make(() -> super.addTicket(chunk, ticket), true);
		}

		@Override
		public boolean removeTicket(long chunk, Ticket ticket) {
			return Notes.make(() -> super.removeTicket(chunk, ticket), true);
		}
	}

	/** The queue of a server. */
	static class Tasks extends BlockableEventLoop<Runnable> {
		Tasks() {
			super("tasks");
		}

		void runAll() {
			runAllTasks();
		}

		@Override
		public Runnable wrapRunnable(Runnable task) {
			return task;
		}

		@Override
		protected boolean shouldRun(Runnable task) {
			return true;
		}

		@Override
		protected Thread getRunningThread() {
			return Thread.currentThread();
		}
	}

	/** What {@code TablesQueueMixin} does. */
	private static final class NotedTasks extends Tasks {
		@Override
		public void schedule(Runnable task) {
			Notes.make(() -> super.schedule(task));
		}
	}

	/** What {@code TablesPoiManagerMixin} and the locks of {@code TablesShared.OfPoints} do. */
	private static final class SharedPoints extends PoiManager {
		SharedPoints() {
			super(INFO, FOLDER, DataFixers.getDataFixer(), false, RegistryAccess.EMPTY, null, HEIGHT);
		}

		@Override
		public synchronized PoiRecord add(BlockPos pos, Holder<PoiType> type) {
			return super.add(pos, type);
		}

		@Override
		public synchronized boolean release(BlockPos pos) {
			return super.release(pos);
		}

		@Override
		public synchronized int sectionsToVillage(SectionPos section) {
			return super.sectionsToVillage(section);
		}

		@Override
		public synchronized Stream<PoiRecord> getInSquare(Predicate<Holder<PoiType>> type, BlockPos pos, int distance, Occupancy occupancy) {
			return PointsOfInterest.collect(super.getInSquare(type, pos, distance, occupancy));
		}

		@Override
		public synchronized Stream<PoiRecord> getInRange(Predicate<Holder<PoiType>> type, BlockPos pos, int distance, Occupancy occupancy) {
			return PointsOfInterest.collect(super.getInRange(type, pos, distance, occupancy));
		}

		@Override
		public synchronized Stream<PoiRecord> getInChunk(Predicate<Holder<PoiType>> type, ChunkPos chunk, Occupancy occupancy) {
			return PointsOfInterest.collect(super.getInChunk(type, chunk, occupancy));
		}

		@Override
		public Optional<BlockPos> take(Predicate<Holder<PoiType>> type, BiPredicate<Holder<PoiType>, BlockPos> condition, BlockPos around, int distance) {
			if (!PointsOfInterest.areShared()) return super.take(type, condition, around, distance);

			return PointsOfInterest.take(this, type, condition, around, distance, HollowLevel::acquire);
		}
	}

	@SuppressWarnings("unchecked")
	private static LevelCallback<Entity> callbacks(ServerLevel level) {
		try {
			Constructor<?> constructor = Class.forName(ServerLevel.class.getName() + "$EntityCallbacks").getDeclaredConstructor(ServerLevel.class);
			constructor.setAccessible(true);
			return (LevelCallback<Entity>) constructor.newInstance(level);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	/** An object whose constructor did not run, so that all its fields are empty. */
	static <T> T empty(Class<T> type) {
		try {
			return type.cast(UNSAFE.allocateInstance(type));
		} catch (InstantiationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	static void set(Object owner, String field, Object value) {
		try {
			field(owner.getClass(), field).set(owner, value);
		} catch (IllegalAccessException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	@SuppressWarnings("unchecked")
	static <T> T get(Object owner, String field) {
		try {
			return (T) field(owner.getClass(), field).get(owner);
		} catch (IllegalAccessException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	/** A method that only the package of the game may call. */
	@SuppressWarnings("unchecked")
	static <T> T call(Object owner, String method, Class<?> parameter, Object value) {
		try {
			Method found = owner.getClass().getDeclaredMethod(method, parameter);
			found.setAccessible(true);
			return (T) found.invoke(owner, value);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	static boolean acquire(PoiRecord point) {
		try {
			Method found = PoiRecord.class.getDeclaredMethod("acquireTicket");
			found.setAccessible(true);
			return (Boolean) found.invoke(point);
		} catch (ReflectiveOperationException e) {
			throw new LinkageError(e.getMessage(), e);
		}
	}

	private static Field field(Class<?> type, String name) {
		for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
			for (Field field : owner.getDeclaredFields()) {
				if (!field.getName().equals(name)) continue;

				field.setAccessible(true);
				return field;
			}
		}

		throw new IllegalArgumentException(type + " has no field " + name);
	}
}
