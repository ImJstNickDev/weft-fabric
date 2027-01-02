/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongIterator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import weftfabric.launch.Features;
import weftfabric.runtime.areas.AreaThread;
import weftfabric.runtime.areas.Here;
import weftfabric.runtime.mixin.census.DistanceManagerAccessor;
import weftfabric.runtime.mixin.census.LevelTickersAccessor;
import weftfabric.runtime.mixin.census.SimulationChunkTrackerAccessor;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Measures where the time of a tick goes and how it is spread over the world. Everything here runs on the server thread,
 * except that a thread of its own writes the result once a minute, and that area threads measure the turns they run.
 */
public final class Census {
	public static final boolean ON = Features.isOn("census");

	private static final Logger LOGGER = LoggerFactory.getLogger("weft-fabric");
	private static final long PERIOD = TimeUnit.SECONDS.toNanos(Math.max(1, Integer.getInteger("weftfabric.census.seconds", 60)));
	/** Not 20: vanilla and many mods work more on every 20th tick, which would then be in all samples or in none. */
	private static final int TICKS_PER_SAMPLE = 19;
	private static final DailyCsv FILE = new DailyCsv(FabricLoader.getInstance().getGameDir().resolve("weft-fabric"), 30);

	private static final TickClock CLOCK = new TickClock();
	/** One for each area thread. The server thread only touches them while no area runs. */
	private static final List<TickClock> AREA_CLOCKS = new CopyOnWriteArrayList<>();
	private static final ThreadLocal<TickClock> AREA_CLOCK = ThreadLocal.withInitial(Census::addAreaClock);
	private static Minute minute = new Minute();
	private static long minuteStart;
	private static long tickStart;
	private static int levelCount;
	/** The number of the dimension that ticks at the moment. */
	private static int currentLevel;
	private static volatile List<String> lastReport = List.of("The first minute is not over yet.");

	private Census() { }

	public static int newLevelNumber() {
		return levelCount++;
	}

	/** The last minute in readable form. */
	static List<String> lastReport() {
		return lastReport;
	}

	/** Starts another part of the work. Returns what {@link #back} needs to continue with the part before it. */
	public static int enter(Part part) {
		return CLOCK.change(part, System.nanoTime());
	}

	/** The same for a part of the dimension that ticks at the moment. */
	public static int enter(LevelPart part) {
		int before = CLOCK.change(TickClock.slot(currentLevel, part), System.nanoTime());
		CLOCK.leaveCell();
		return before;
	}

	public static int enter(ServerLevel newLevel) {
		currentLevel = numberOf(newLevel);
		return enter(LevelPart.OTHER);
	}

	public static void back(int slot) {
		CLOCK.change(slot, System.nanoTime());
	}

	/** What follows happens at this place. */
	public static void at(ServerLevel where, ChunkPos pos) {
		if (CLOCK.isSampling()) moveTo(AreaMap.cellOf(numberOf(where), pos.x, pos.z));
	}

	public static void at(ServerLevel where, BlockPos pos) {
		if (CLOCK.isSampling()) moveTo(AreaMap.cellOf(numberOf(where), pos.getX() >> 4, pos.getZ() >> 4));
	}

	public static void at(ServerLevel where, TickingBlockEntity ticker) {
		if (CLOCK.isSampling()) at(where, ticker.getPos());
	}

	private static void moveTo(long cell) {
		TickClock clock = clock();
		if (!clock.isIn(cell)) clock.enterCell(cell, System.nanoTime());
	}

	/** The turn at this place is over. Only areas need that: what their thread does next can be to wait for the others. */
	public static void leave() {
		if (CLOCK.isSampling() && Here.get() != null) clock().leaveCell(System.nanoTime());
	}

	private static TickClock clock() {
		return Thread.currentThread() instanceof AreaThread ? AREA_CLOCK.get() : CLOCK;
	}

	private static TickClock addAreaClock() {
		TickClock clock = new TickClock();
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), System.nanoTime()); // any part that happens at a place
		clock.startSample();
		AREA_CLOCKS.add(clock);
		return clock;
	}

	public static void runFunction(ResourceLocation id, Runnable function) {
		int before = enter(Part.FUNCTIONS);
		long start = CLOCK.lastChange();
		function.run();
		back(before);
		minute.functions.addTo(id, CLOCK.lastChange() - start);
	}

	public static void startTick(int number) {
		CLOCK.startTick(System.nanoTime());
		tickStart = CLOCK.lastChange();

		if (number % TICKS_PER_SAMPLE == 0) {
			CLOCK.startSample();
			AREA_CLOCKS.forEach(TickClock::startSample);
		}

		if (minuteStart == 0) { // the first tick: leave out what the server did to start
			minuteStart = tickStart;
			CLOCK.takeSlots();
		}
	}

	/** Ends a tick, or a look at an empty server that vanilla has paused. */
	public static void endTick(MinecraftServer server, boolean paused) {
		CLOCK.endTick(System.nanoTime());
		long now = CLOCK.lastChange();

		if (!paused) {
			long duration = now - tickStart;
			minute.addTick(duration);
			if (CLOCK.isSampling()) minute.addSample(duration, findAreas(server), endSample());
		}

		if (now - minuteStart >= PERIOD) {
			Minute done = minute;
			done.nanos = now - minuteStart;
			done.slots = CLOCK.takeSlots();
			minute = new Minute();
			minuteStart = now;

			if (done.tickCount() > 0) {
				count(server, done);
				Thread.ofPlatform().daemon().name("weft-fabric census").start(() -> report(done));
			}
		}
	}

	/** Returns the nanoseconds per cell on all threads together. */
	private static Long2LongOpenHashMap endSample() {
		Long2LongOpenHashMap cells = CLOCK.endSample();

		for (TickClock clock : AREA_CLOCKS) {
			for (Long2LongMap.Entry cell : clock.endSample().long2LongEntrySet()) cells.addTo(cell.getLongKey(), cell.getLongValue());
		}

		return cells;
	}

	private static AreaMap findAreas(MinecraftServer server) {
		// A player loads chunks up to view distance + 2, and blocks tick up to simulation distance + 1.
		int loadedAround = Math.max(1, server.getPlayerList().getViewDistance() + 1 - server.getPlayerList().getSimulationDistance());
		AreaMap areas = new AreaMap();

		for (ServerLevel level : server.getAllLevels()) {
			var tracker = ((DistanceManagerAccessor) level.getChunkSource().chunkMap.getDistanceManager()).getSimulationChunkTracker();
			LongIterator chunks = ((SimulationChunkTrackerAccessor) tracker).getChunks().keySet().iterator();

			while (chunks.hasNext()) {
				long chunk = chunks.nextLong();
				areas.add(numberOf(level), ChunkPos.getX(chunk), ChunkPos.getZ(chunk), loadedAround);
			}
		}

		areas.connect();
		return areas;
	}

	private static void count(MinecraftServer server, Minute done) {
		done.players = server.getPlayerCount();

		for (ServerLevel level : server.getAllLevels()) {
			int entities = 0;

			for (Entity entity : level.getAllEntities()) {
				if (entity instanceof Player) continue;

				done.entities[kindOf(entity).ordinal()]++;
				entities++;
			}

			ResourceLocation id = level.dimension().location();
			String name = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
			int blockEntities = ((LevelTickersAccessor) level).getBlockEntityTickers().size();
			done.levels.add(new Minute.Level(numberOf(level), name, entities, blockEntities, level.getChunkSource().getLoadedChunksCount()));
		}
	}

	private static Minute.EntityKind kindOf(Entity entity) {
		if (entity instanceof AbstractVillager) return Minute.EntityKind.VILLAGERS;
		if (entity instanceof ItemEntity) return Minute.EntityKind.ITEMS;

		MobCategory category = entity.getType().getCategory();
		if (category == MobCategory.MISC) return Minute.EntityKind.OTHER_ENTITIES;
		return category == MobCategory.MONSTER ? Minute.EntityKind.MONSTERS : Minute.EntityKind.ANIMALS;
	}

	private static void report(Minute done) {
		LocalDateTime time = LocalDateTime.now();
		MinuteReport report = new MinuteReport(done, time);
		lastReport = report.lines();

		try {
			FILE.append(time.toLocalDate(), report.columns());
		} catch (IOException e) {
			LOGGER.warn("Could not write the census", e);
		}
	}

	private static int numberOf(ServerLevel level) {
		return ((CensusLevel) level).weft$censusNumber();
	}
}
