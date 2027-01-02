/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.objects.Object2IntMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner.SpawnState;
import net.minecraft.world.level.PotentialCalculator;

/**
 * The numbers of mobs that one area sees while mobs spawn: those of the level at the start of the tick, and what the area itself
 * has added since. Nobody changes the numbers of the level before all areas are done. Then they get the additions, in the order of
 * the areas, so it does not matter who was faster.
 */
public final class AreaSpawns {
	private static final int CATEGORIES = MobCategory.values().length;

	/** Implemented by the numbers of the level. */
	public interface LevelNumbers {
		/** In the whole level. */
		Object2IntOpenHashMap<MobCategory> weft$mobs();

		/** Some biomes keep a distance between mobs with these. */
		PotentialCalculator weft$charges();

		LocalMobCapCalculator weft$nearPlayers();

		/** The same with other parts. */
		SpawnState weft$with(Object2IntOpenHashMap<MobCategory> mobs, PotentialCalculator charges, LocalMobCapCalculator nearPlayers);
	}

	/** Implemented by the numbers around the players. */
	public interface PlayerNumbers {
		/** Null if nobody has asked for this chunk yet. */
		@Nullable List<ServerPlayer> weft$knownPlayers(long chunk);

		/** Null if no mob has been counted for this player. */
		@Nullable Object2IntMap<MobCategory> weft$mobsNear(ServerPlayer player);
	}

	private record NewMob(ChunkPos chunk, MobCategory category) { }

	private record NewCharge(BlockPos pos, double charge) { }

	private final LevelNumbers ofLevel;
	private final SpawnState state;
	private final List<NewMob> newMobs = new ArrayList<>();
	private final List<NewCharge> newCharges = new ArrayList<>();

	AreaSpawns(SpawnState ofLevel, ChunkMap chunks) {
		this.ofLevel = (LevelNumbers) ofLevel;
		state = this.ofLevel.weft$with(new Object2IntOpenHashMap<>(this.ofLevel.weft$mobs()), new Charges(this.ofLevel.weft$charges()), new NearPlayers(chunks));
	}

	/** What the game gets instead of the numbers of the level. */
	SpawnState state() {
		return state;
	}

	/** Only at rest, and once. */
	void addToLevel() {
		LocalMobCapCalculator nearPlayers = ofLevel.weft$nearPlayers();

		for (NewMob mob : newMobs) {
			ofLevel.weft$mobs().addTo(mob.category, 1);
			nearPlayers.addMob(mob.chunk, mob.category);
		}

		for (NewCharge charge : newCharges) ofLevel.weft$charges().addCharge(charge.pos, charge.charge);
	}

	private final class Charges extends PotentialCalculator {
		private final PotentialCalculator before;
		/** One for each, because the last digits of a sum depend on the order in which it is added up. */
		private final List<PotentialCalculator> added = new ArrayList<>();

		private Charges(PotentialCalculator before) {
			this.before = before;
		}

		@Override
		public void addCharge(BlockPos pos, double charge) {
			if (charge == 0) return;

			PotentialCalculator one = new PotentialCalculator();
			one.addCharge(pos, charge);
			added.add(one);
			newCharges.add(new NewCharge(pos, charge));
		}

		@Override
		public double getPotentialEnergyChange(BlockPos pos, double charge) {
			if (charge == 0) return 0;

			double sum = before.getPotentialEnergyChange(pos, 1);
			for (PotentialCalculator one : added) sum += one.getPotentialEnergyChange(pos, 1);
			return sum * charge;
		}
	}

	/** The mobs around one player. */
	private static final class Crowd {
		private final int[] mobs = new int[CATEGORIES];
		/** The game lets every mob spawn near a player for whom it has counted none. */
		private boolean isEmpty = true;
	}

	private final class NearPlayers extends LocalMobCapCalculator {
		private final ChunkMap chunks;
		private final PlayerNumbers before = (PlayerNumbers) ofLevel.weft$nearPlayers();
		private final Map<ServerPlayer, Crowd> crowds = new Reference2ObjectOpenHashMap<>();
		/** The game asks several times for the same chunk, one after the other. */
		private long lastChunk = ChunkPos.INVALID_CHUNK_POS;
		private final List<Crowd> ofLastChunk = new ArrayList<>();

		private NearPlayers(ChunkMap chunks) {
			super(chunks);
			this.chunks = chunks;
		}

		private List<Crowd> crowdsNear(ChunkPos chunk) {
			if (chunk.toLong() == lastChunk) return ofLastChunk;

			List<ServerPlayer> players = before.weft$knownPlayers(chunk.toLong());
			if (players == null) players = chunks.getPlayersCloseForSpawning(chunk);

			ofLastChunk.clear();
			for (ServerPlayer player : players) ofLastChunk.add(crowds.computeIfAbsent(player, this::crowdAtStart));
			lastChunk = chunk.toLong();
			return ofLastChunk;
		}

		private Crowd crowdAtStart(ServerPlayer player) {
			Crowd crowd = new Crowd();
			Object2IntMap<MobCategory> counted = before.weft$mobsNear(player);

			if (counted != null) {
				crowd.isEmpty = false;
				for (Object2IntMap.Entry<MobCategory> entry : counted.object2IntEntrySet()) crowd.mobs[entry.getKey().ordinal()] = entry.getIntValue();
			}

			return crowd;
		}

		@Override
		public void addMob(ChunkPos chunk, MobCategory category) {
			for (Crowd crowd : crowdsNear(chunk)) {
				crowd.mobs[category.ordinal()]++;
				crowd.isEmpty = false;
			}

			newMobs.add(new NewMob(chunk, category));
		}

		@Override
		public boolean canSpawn(MobCategory category, ChunkPos chunk) {
			for (Crowd crowd : crowdsNear(chunk)) {
				if (crowd.isEmpty || crowd.mobs[category.ordinal()] < category.getMaxInstancesPerChunk()) return true;
			}

			return false;
		}
	}
}
