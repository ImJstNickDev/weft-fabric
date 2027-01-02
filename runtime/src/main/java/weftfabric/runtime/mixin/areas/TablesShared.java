/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSortedSet;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.AllEntities;
import weftfabric.runtime.areas.NavigatingMobs;
import weftfabric.runtime.areas.SectionIds;
import weftfabric.runtime.areas.SectionTable;
import weftfabric.runtime.areas.SharedTables;
import weftfabric.runtime.areas.TickingEntities;
import weftfabric.runtime.areas.TrackerTable;
import weftfabric.runtime.areas.WorkLists;

import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.stats.StatType;
import net.minecraft.util.ClassTreeIdRegistry;
import net.minecraft.util.debug.DebugPoiInfo;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.InfestedBlock;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapIndex;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.CommandStorage;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraft.world.ticks.LevelTicks;

/** The tables of the game that several areas use. docs/threads.md says why each of them is as it is. */
abstract class TablesShared {
	// Nobody changes these while areas run.

	@Mixin(PersistentEntitySectionManager.class)
	abstract static class OfEntities {
		@Shadow
		@Final
		@SharedState.Replace(by = AllEntities.class, method = "of", count = 1)
		private EntityLookup<?> visibleEntityStorage;

		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "set", count = 1)
		Set<UUID> knownUuids;
	}

	@Mixin(EntitySectionStorage.class)
	abstract static class OfSections {
		@Shadow
		@Final
		@SharedState.Replace(by = SectionTable.class, method = "of", count = 1)
		private Long2ObjectMap<?> sections;

		@Shadow
		@Final
		@SharedState.Replace(by = SectionIds.class, method = "of", count = 1)
		private LongSortedSet sectionIds;
	}

	@Mixin(ServerLevel.class)
	abstract static class OfServerLevel {
		@Shadow
		@Final
		@SharedState.Replace(by = TickingEntities.class, method = "of", count = 1)
		EntityTickList entityTickList;

		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "events", count = 1)
		private ObjectLinkedOpenHashSet<BlockEventData> blockEvents;

		/** Lithium makes another table at the end of the constructor. */
		@Shadow
		@Final
		@SharedState.Replace(by = NavigatingMobs.class, method = "ofMobs", count = 2)
		Set<Mob> navigatingMobs;
	}

	@Mixin(ChunkMap.class)
	abstract static class OfChunkMap {
		@Shadow
		@Final
		@SharedState.Replace(by = TrackerTable.class, method = "of", count = 1)
		private Int2ObjectMap<?> entityMap;

		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "unsavedChunks", count = 1)
		private LongSet chunksToEagerlySave;
	}

	// Work for later in the tick.

	@Mixin(Level.class)
	abstract static class OfLevel {
		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "tickers", count = 1)
		protected List<TickingBlockEntity> blockEntityTickers;

		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "tickers", count = 1)
		private List<TickingBlockEntity> pendingBlockEntityTickers;
	}

	@Mixin(ServerChunkCache.class)
	abstract static class OfChunkCache {
		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "changedChunks", count = 1)
		private Set<ChunkHolder> chunkHoldersToBroadcast;
	}

	@Mixin(LevelTicks.class)
	abstract static class OfTicks {
		@Shadow
		@Final
		@SharedState.Replace(by = WorkLists.class, method = "nextTicks", count = 1)
		private Long2LongMap nextTickForContainer;
	}

	// One access is one step.

	@Mixin(SimpleCriterionTrigger.class)
	abstract static class OfCriterion {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "map", count = 1)
		private Map<?, ?> players;
	}

	@Mixin(CommandStorage.class)
	abstract static class OfCommands {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "map", count = 1)
		private Map<String, ?> namespaces;
	}

	@Mixin(ObjectiveCriteria.class)
	abstract static class OfCriteria {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "map", count = 1)
		private static Map<String, ObjectiveCriteria> CRITERIA_CACHE;
	}

	/** Everybody in it has a name, and his scores and his team only change in his own area. */
	@Mixin(Scoreboard.class)
	abstract static class OfScoreboard {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "locked", count = 1)
		private Map<String, ?> playerScores;

		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "teams", count = 1)
		private Object2ObjectMap<String, PlayerTeam> teamsByPlayer;
	}

	@Mixin(PlayerTeam.class)
	abstract static class OfTeam {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "set", count = 1)
		private Set<String> players;
	}

	@Mixin(StatType.class)
	abstract static class OfStatistics {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "locked", count = 1)
		private Map<?, ?> map;
	}

	@Mixin(InfestedBlock.class)
	abstract static class OfInfestedBlocks {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "locked", count = 1)
		private static Map<BlockState, BlockState> HOST_TO_INFESTED_STATES;

		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "locked", count = 1)
		private static Map<BlockState, BlockState> INFESTED_TO_HOST_STATES;
	}

	@Mixin(FlowingFluid.class)
	abstract static class OfFluids {
		@Shadow
		@Final
		@SharedState.Replace(by = SharedTables.class, method = "shapes", count = 1)
		private Map<FluidState, VoxelShape> shapes;
	}

	// A lock around one short operation.

	/**
	 * A text says for which language it was taken apart before it has the parts, so somebody else would get an empty name. Carpet TIS
	 * Addition looks at the text, and owo looks in its own table first.
	 */
	@Mixin(TranslatableContents.class)
	abstract static class OfTexts {
		@Shadow
		@SharedState.Lock(handlers = 2)
		private void decompose() {
			throw new AssertionError();
		}
	}

	/** Lithium brings its own searches. */
	@Mixin(PoiManager.class)
	abstract static class OfPoints {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract PoiRecord add(BlockPos pos, Holder<PoiType> type);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract void remove(BlockPos pos);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract boolean release(BlockPos pos);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract boolean exists(BlockPos pos, Predicate<Holder<PoiType>> type);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract Optional<Holder<PoiType>> getType(BlockPos pos);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract DebugPoiInfo getDebugPoiInfo(BlockPos pos);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract int sectionsToVillage(SectionPos section);

		@Shadow
		@SharedState.Lock(handlers = 2)
		public abstract Stream<PoiRecord> getInSquare(Predicate<Holder<PoiType>> type, BlockPos pos, int distance, PoiManager.Occupancy occupancy);

		@Shadow
		@SharedState.Lock(handlers = 5)
		public abstract Stream<PoiRecord> getInRange(Predicate<Holder<PoiType>> type, BlockPos pos, int distance, PoiManager.Occupancy occupancy);

		@Shadow
		@SharedState.Lock(handlers = 2)
		public abstract Stream<PoiRecord> getInChunk(Predicate<Holder<PoiType>> type, ChunkPos chunk, PoiManager.Occupancy occupancy);
	}

	@Mixin(DimensionDataStorage.class)
	abstract static class OfSavedData {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract <T extends SavedData> T computeIfAbsent(SavedDataType<T> type);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract <T extends SavedData> T get(SavedDataType<T> type);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract <T extends SavedData> void set(SavedDataType<T> type, T data);
	}

	@Mixin(MapItemSavedData.class)
	abstract static class OfMap {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract void removedFromFrame(BlockPos pos, int frame);
	}

	@Mixin(MapIndex.class)
	abstract static class OfMapNumbers {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract MapId getNextMapId();
	}

	/** The first entity of a kind defines what it tells the players, while others are made that count it. */
	@Mixin(ClassTreeIdRegistry.class)
	abstract static class OfEntityData {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract int getLastIdFor(Class<?> type);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract int define(Class<?> type);
	}
}
