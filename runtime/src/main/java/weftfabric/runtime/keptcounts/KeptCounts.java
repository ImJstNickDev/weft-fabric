/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.keptcounts;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleMap;
import it.unimi.dsi.fastutil.objects.Reference2DoubleOpenHashMap;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.Slices;
import weftfabric.runtime.mixin.keptcounts.LocalMobCapCalculatorAccessor;
import weftfabric.runtime.mixin.keptcounts.MobCountsAccessor;
import weftfabric.runtime.mixin.keptcounts.NaturalSpawnerInvoker;
import weftfabric.runtime.mixin.keptcounts.SpawnStateAccessor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Counts the mobs of one level for the mob caps. The game walks over all of them in every tick, we only look at those
 * that have changed.
 */
public final class KeptCounts {
	private static final String FEATURE = "kept-counts";
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final MobCategory[] CATEGORIES = MobCategory.values();
	/** So many mobs of which a biome wants to know the charge take the server thread about 0.15 ms alone. */
	private static final int FEWEST = 500;

	private record Charge(Entity entity, double charge) { }

	/** An entity that remembers how it is counted. */
	public interface Counted {
		@Nullable KeptMob weft$kept();

		void weft$setKept(@Nullable KeptMob mob);
	}

	private static final class Kept extends KeptMob {
		final Entity entity;
		final ChunkCounts counts;

		Kept(Entity entity, ChunkCounts counts, int kind, boolean isAsked, boolean mayCharge) {
			super(kind, isAsked, mayCharge);
			this.entity = entity;
			this.counts = counts;
		}

		@Override
		boolean countsNow() {
			return !(entity instanceof Mob mob && (mob.isPersistenceRequired() || mob.requiresCustomPersistence()));
		}

		@Override
		long chunkNow() {
			return ChunkPos.asLong(entity.blockPosition());
		}
	}

	/** For the game an entity with a category that is not a mob counts for the level, but not for a player. Those are behind the others. */
	private final ChunkCounts counts = new ChunkCounts(2 * CATEGORIES.length);
	/** Filled when needed, also by areas. */
	private final Map<EntityType<?>, Boolean> charging = new ConcurrentHashMap<>();
	private boolean hasWarned;

	public void added(Entity entity) {
		int kind = entity.getType().getCategory().ordinal();
		if (kind == MobCategory.MISC.ordinal()) return;

		removed(entity);
		boolean isMob = entity instanceof Mob;
		// A raid takes its raiders in and lets them go in several ways, and nobody knows what the mobs of a mod do.
		boolean isAsked = isMob && (entity instanceof Raider || !entity.getClass().getName().startsWith("net.minecraft."));
		Kept kept = new Kept(entity, counts, isMob ? kind : kind + CATEGORIES.length, isAsked, mayCharge(entity));
		((Counted) entity).weft$setKept(kept);
		counts.changed(kept);
	}

	public void removed(Entity entity) {
		if (!(((Counted) entity).weft$kept() instanceof Kept kept)) return;

		((Counted) entity).weft$setKept(null);
		kept.isGone = true;
		kept.counts.changed(kept);
	}

	/** It is in another chunk, or it may have started or stopped to count. */
	public static void changed(Entity entity) {
		if (((Counted) entity).weft$kept() instanceof Kept kept) kept.counts.changed(kept);
	}

	private boolean mayCharge(Entity entity) {
		EntityType<?> type = entity.getType();
		Boolean known = charging.get(type);

		if (known == null) {
			known = entity.registryAccess().lookupOrThrow(Registries.BIOME).stream().anyMatch(biome -> biome.getMobSettings().getMobSpawnCost(type) != null);
			charging.put(type, known);
		}

		return known;
	}

	/** In verify mode the game counts as well, and its result is used. */
	public NaturalSpawner.SpawnState createState(int spawnableChunks, Iterable<Entity> all, NaturalSpawner.ChunkGetter chunks, LocalMobCapCalculator caps, ChunkMap map,
			Function<LocalMobCapCalculator, NaturalSpawner.SpawnState> original) {
		if (VERIFY == null) return count(spawnableChunks, all, chunks, caps);

		NaturalSpawner.SpawnState ret = original.apply(caps);
		LocalMobCapCalculator ourCaps = new LocalMobCapCalculator(map);
		compare(ret, caps, count(spawnableChunks, all, chunks, ourCaps), ourCaps, all);
		return ret;
	}

	private NaturalSpawner.SpawnState count(int spawnableChunks, Iterable<Entity> all, NaturalSpawner.ChunkGetter chunks, LocalMobCapCalculator caps) {
		counts.update(chunk -> find(chunks, chunk) != null, this::warn);
		Object2IntOpenHashMap<MobCategory> totals = new Object2IntOpenHashMap<>();

		for (MobCategory category : CATEGORIES) {
			int total = counts.total(category.ordinal()) + counts.total(category.ordinal() + CATEGORIES.length);
			if (total > 0) totals.put(category, total);
		}

		for (ChunkCounts.Cell cell : counts.cells()) {
			if (cell.isComplete()) addMobs(cell, caps);
		}

		PotentialCalculator charges = new PotentialCalculator();
		addCharges(charges, all, chunks);
		return SpawnStateAccessor.weft$create(spawnableChunks, totals, charges, caps);
	}

	/** The first one of a kind goes the way of the game, which makes what is missing. The others only change its numbers. */
	private static void addMobs(ChunkCounts.Cell cell, LocalMobCapCalculator caps) {
		LocalMobCapCalculatorAccessor access = (LocalMobCapCalculatorAccessor) caps;
		List<ServerPlayer> near = access.weft$getPlayersNear(cell.pos);
		if (near.isEmpty()) return;

		for (MobCategory category : CATEGORIES) {
			int others = cell.mobs[category.ordinal()] - 1;
			if (others < 0) continue;

			caps.addMob(cell.pos, category);
			if (others == 0) continue;
			for (ServerPlayer player : near) ((MobCountsAccessor) access.weft$playerMobCounts().get(player)).weft$counts().mergeInt(category, others, Integer::sum);
		}
	}

	/** The last digits of a sum depend on the order, so it has to be the one of {@code all}. */
	private void addCharges(PotentialCalculator charges, Iterable<Entity> all, NaturalSpawner.ChunkGetter chunks) {
		KeptMob[] charging = counts.charging().toArray(KeptMob[]::new);
		List<?>[] costs = new List<?>[Slices.count(charging.length, FEWEST)];
		Slices.run(charging.length, costs.length, (slice, from, to) -> costs[slice] = findCharges(charging, from, to, chunks));
		Reference2DoubleMap<Entity> found = new Reference2DoubleOpenHashMap<>();

		for (List<?> some : costs) {
			for (Object charge : some) found.put(((Charge) charge).entity, ((Charge) charge).charge);
		}

		if (found.isEmpty()) return;

		int left = found.size();

		for (Entity entity : all) {
			if (!found.containsKey(entity)) continue;

			charges.addCharge(entity.blockPosition(), found.getDouble(entity));
			if (--left == 0) return;
		}
	}

	private static List<Charge> findCharges(KeptMob[] mobs, int from, int to, NaturalSpawner.ChunkGetter chunks) {
		List<Charge> ret = new ArrayList<>();

		for (int i = from; i < to; i++) {
			if (!mobs[i].counts) continue;

			LevelChunk chunk = find(chunks, mobs[i].chunk);
			if (chunk == null) continue;

			Entity entity = ((Kept) mobs[i]).entity;
			MobSpawnSettings.MobSpawnCost cost = NaturalSpawnerInvoker.weft$getRoughBiome(entity.blockPosition(), chunk).getMobSettings().getMobSpawnCost(entity.getType());
			if (cost != null) ret.add(new Charge(entity, cost.charge()));
		}

		return ret;
	}

	/** Null if the chunk is not complete. */
	private static @Nullable LevelChunk find(NaturalSpawner.ChunkGetter chunks, long chunk) {
		LevelChunk[] found = new LevelChunk[1];
		chunks.query(chunk, complete -> found[0] = complete);
		return found[0];
	}

	private void warn(KeptMob mob) {
		Entity entity = ((Kept) mob).entity;
		if (VERIFY != null) VERIFY.report(() -> "nobody told us about a change of " + entity);
		if (hasWarned) return;

		hasWarned = true;
		LOGGER.warn("[weft-fabric] {}: a change was missed and the number of mobs is repaired now. Later ones are not reported: {}", FEATURE, entity);
	}

	private static void compare(NaturalSpawner.SpawnState state, LocalMobCapCalculator caps, NaturalSpawner.SpawnState ours, LocalMobCapCalculator ourCaps, Iterable<Entity> all) {
		VERIFY.countComparison();

		if (!state.getMobCategoryCounts().equals(ours.getMobCategoryCounts())) {
			VERIFY.report(() -> "expected " + state.getMobCategoryCounts() + ", got " + ours.getMobCategoryCounts());
		}

		Map<ServerPlayer, ?> near = ((LocalMobCapCalculatorAccessor) caps).weft$playerMobCounts();
		Map<ServerPlayer, ?> ourNear = ((LocalMobCapCalculatorAccessor) ourCaps).weft$playerMobCounts();
		Set<ServerPlayer> players = new HashSet<>(near.keySet());
		players.addAll(ourNear.keySet());

		for (ServerPlayer player : players) {
			Object expected = numbers(near.get(player));
			Object got = numbers(ourNear.get(player));
			if (!Objects.equals(expected, got)) VERIFY.report(() -> "around " + player + " expected " + expected + ", got " + got);
		}

		PotentialCalculator charges = ((SpawnStateAccessor) state).weft$spawnPotential();
		PotentialCalculator ourCharges = ((SpawnStateAccessor) ours).weft$spawnPotential();

		for (Entity entity : all) {
			BlockPos pos = entity.blockPosition().above();
			double expected = charges.getPotentialEnergyChange(pos, 1);
			double got = ourCharges.getPotentialEnergyChange(pos, 1);

			if (Double.compare(expected, got) != 0) {
				VERIFY.report(() -> "charge at " + pos + ": expected " + expected + ", got " + got);
				return;
			}
		}
	}

	private static @Nullable Object numbers(@Nullable Object mobCounts) {
		return mobCounts == null ? null : ((MobCountsAccessor) mobCounts).weft$counts();
	}
}
