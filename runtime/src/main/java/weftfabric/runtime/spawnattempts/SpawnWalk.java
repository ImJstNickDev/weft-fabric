/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import java.util.Arrays;

import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.structuremobs.StructureMobs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings.SpawnerData;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/**
 * Goes the way of one attempt to spawn mobs with a copy of the generator, and draws the same numbers as the game. An
 * attempt starts at a block of the chunk. From there up to three groups walk a few steps, and the first step at a good
 * distance from the players chooses the kind of mob. Nearly all attempts end without a mob, most of them at the first block.
 *
 * <p>Each level has one of these. Only the thread that lets mobs spawn in the level uses it.
 */
public final class SpawnWalk {
	/** A mob could appear. All other results are states of the generator, which are never negative. */
	public static final long UNDECIDED = -1;
	private static final double CLOSEST = 24;

	/** The private method of the game that asks structures, biomes and mods which mobs can appear at a place. */
	public interface Mobs {
		WeightedList<SpawnerData> at(ServerLevel level, StructureManager structures, ChunkGenerator generator, MobCategory category, BlockPos pos, Holder<Biome> biome);
	}

	/** A level that keeps its walk. */
	public interface Keeping {
		SpawnWalk weft$spawnWalk();
	}

	private final ServerLevel level;
	private final Mobs mobs;
	private final Dice dice = new Dice();
	private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

	/** The chunk of the last attempt and those around it, as far as somebody has asked for them in this tick. */
	private final LevelChunk[] around = new LevelChunk[9];
	private long tick;
	private int minChunkX, minChunkZ;

	/** The last kind of mob that was asked for, and where it can live. A group asks the same again at each step. */
	private @Nullable EntityType<?> lastType;
	private @Nullable SpawnPlacementType lastPlace;

	private int startX, startZ;
	/** No player is too close to a step that is less than this far from the start. */
	private double room;

	public SpawnWalk(ServerLevel level, Mobs mobs) {
		this.level = level;
		this.mobs = mobs;
	}

	/**
	 * Makes an attempt as far as no mob appears.
	 *
	 * @param state of the generator before the attempt
	 * @return the state after it, or {@link #UNDECIDED} if the game has to make this attempt itself
	 */
	public long tryWithoutMob(LevelChunk chunk, MobCategory category, long state) {
		if (around[4] != chunk || tick != level.getGameTime()) {
			Arrays.fill(around, null);
			around[4] = chunk;
			tick = level.getGameTime();
			minChunkX = chunk.getPos().x - 1;
			minChunkZ = chunk.getPos().z - 1;
		}

		dice.state = state;
		return endsWithoutMob(chunk, category) ? dice.state : UNDECIDED;
	}

	private boolean endsWithoutMob(LevelChunk chunk, MobCategory category) {
		startX = chunk.getPos().getMinBlockX() + dice.nextInt(16);
		startZ = chunk.getPos().getMinBlockZ() + dice.nextInt(16);
		int y = Mth.randomBetweenInclusive(dice, level.getMinY(), chunk.getHeight(Heightmap.Types.WORLD_SURFACE, startX, startZ) + 1);
		if (y <= level.getMinY() || startsInBlock(chunk, y)) return true;

		double nearest = distanceToPlayer(startX, y, startZ);
		room = nearest < 0 ? 0 : Math.sqrt(nearest) - CLOSEST - 0.001;

		for (int group = 0; group < 3; group++) {
			int x = startX, z = startZ;
			SpawnerData mob = null;
			int steps = Mth.ceil(dice.nextFloat() * 4);

			for (int step = 0; step < steps; step++) {
				x += dice.nextInt(6) - dice.nextInt(6);
				z += dice.nextInt(6) - dice.nextInt(6);

				if (mob != null) {
					if (canAppear(mob.type(), category, x, y, z) && isAllowed(x, y, z)) return false;
				} else if (isAllowed(x, y, z)) {
					mob = choose(category, x, y, z);
					if (mob == null) break;

					steps = mob.minCount() + dice.nextInt(1 + mob.maxCount() - mob.minCount());
					if (canAppear(mob.type(), category, x, y, z)) return false;
				}
			}
		}

		return true;
	}

	private boolean startsInBlock(LevelChunk chunk, int y) {
		long cell = SpawnCells.bit(startX, y, startZ);
		if ((closedCells(chunk, y) & cell) != 0) return true;
		if ((airCells(chunk, y) & cell) != 0) return false;

		pos.set(startX, y, startZ);
		return chunk.getBlockState(pos).isRedstoneConductor(chunk, pos);
	}

	/** Whether a step is at the right distance from the players and from the place where they appear, and in a chunk where mobs live. */
	private boolean isAllowed(int x, int y, int z) {
		if (room <= 0 || Mth.square((double) x - startX) + Mth.square((double) z - startZ) >= room * room) {
			if (distanceToPlayer(x, y, z) <= CLOSEST * CLOSEST) return false;
		}

		LevelData.RespawnData respawn = level.getRespawnData();
		if (respawn.dimension() == level.dimension() && respawn.pos().closerToCenterThan(new Vec3(x + 0.5, y, z + 0.5), CLOSEST)) return false;

		int chunkX = SectionPos.blockToSectionCoord(x), chunkZ = SectionPos.blockToSectionCoord(z);
		return chunkX == minChunkX + 1 && chunkZ == minChunkZ + 1 || level.canSpawnEntitiesInChunk(new ChunkPos(chunkX, chunkZ));
	}

	/** The square of the distance. It is -1 if there is nobody, and then the game does not choose a mob either. */
	private double distanceToPlayer(int x, int y, int z) {
		Player player = level.getNearestPlayer(x + 0.5, y, z + 0.5, -1, false);
		return player == null ? -1 : player.distanceToSqr(x + 0.5, y, z + 0.5);
	}

	/** Returns null if there is no mob of this category. */
	private @Nullable SpawnerData choose(MobCategory category, int x, int y, int z) {
		Holder<Biome> biome = biome(x, y, z);
		if (category == MobCategory.WATER_AMBIENT && biome.is(BiomeTags.REDUCED_WATER_AMBIENT_SPAWNS) && dice.nextFloat() < 0.98F) return null;

		return mobs.at(level, level.structureManager(), level.getChunkSource().getGenerator(), category, pos.set(x, y, z), biome).getRandom(dice).orElse(null);
	}

	/**
	 * Biomes are stored for cells of 4 blocks, and the game chooses between the eight around the block. Mostly all of them
	 * lie in sections that have only one biome.
	 */
	private Holder<Biome> biome(int x, int y, int z) {
		Holder<Biome> only = null;

		for (int chunkX = x - 2 >> 4; chunkX <= x + 2 >> 4; chunkX++) {
			for (int chunkZ = z - 2 >> 4; chunkZ <= z + 2 >> 4; chunkZ++) {
				LevelChunk chunk = chunk(chunkX, chunkZ);

				for (int sectionY = y - 2 >> 4; sectionY <= y + 2 >> 4; sectionY++) {
					LevelChunkSection section = chunk == null ? null : section(chunk, sectionY);
					if (section == null || section.getBiomes().bitsPerEntry() != 0) return level.getBiome(pos.set(x, y, z));

					Holder<Biome> biome = section.getNoiseBiome(0, 0, 0);
					if (only == null) only = biome;
					if (only != biome) return level.getBiome(pos.set(x, y, z));
				}
			}
		}

		return only;
	}

	/** False if this kind of mob certainly has no place there. All checks that draw a number come after this one. */
	private boolean canAppear(EntityType<?> type, MobCategory category, int x, int y, int z) {
		if (type != lastType) {
			lastType = type;
			lastPlace = SpawnPlacements.getPlacementType(type);
		}

		SpawnPlacementType place = lastPlace;
		boolean onGround = place == SpawnPlacementTypes.ON_GROUND;
		LevelChunk chunk = chunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
		if (chunk == null || !onGround && place != SpawnPlacementTypes.IN_WATER && place != SpawnPlacementTypes.IN_LAVA) return true;
		// the game asks such a structure again at every step, and may load the chunk in which it begins
		if (chunk.hasAnyStructureReferences() && StructureMobs.mayHaveMobs(chunk, category, level)) return true;

		if ((closedCells(chunk, y) & SpawnCells.bit(x, y, z)) != 0) return false;

		int needed = onGround ? y - 1 : y;
		if ((airCells(chunk, needed) & SpawnCells.bit(x, needed, z)) != 0 || !place.isSpawnPositionOk(level, pos.set(x, y, z), type)) return false;

		return type.canSpawnFarFromPlayer() || distanceToPlayer(x, y, z) <= Mth.square((double) type.getCategory().getDespawnDistance());
	}

	private long closedCells(LevelChunk chunk, int y) {
		return section(chunk, SectionPos.blockToSectionCoord(y)) instanceof SpawnCells.Known known ? known.weft$closedCells() : 0;
	}

	private long airCells(LevelChunk chunk, int y) {
		return section(chunk, SectionPos.blockToSectionCoord(y)) instanceof SpawnCells.Known known ? known.weft$airCells() : 0;
	}

	/** Returns null above and below the world. */
	private static @Nullable LevelChunkSection section(LevelChunk chunk, int sectionY) {
		int index = chunk.getSectionIndexFromSectionY(sectionY);
		return index >= 0 && index < chunk.getSectionsCount() ? chunk.getSection(index) : null;
	}

	/** Finds the chunks around the last attempt faster than the game. Returns null if the chunk is not loaded. */
	public @Nullable LevelChunk chunk(int chunkX, int chunkZ) {
		int x = chunkX - minChunkX, z = chunkZ - minChunkZ;
		if (x < 0 || x > 2 || z < 0 || z > 2 || tick != level.getGameTime()) return level.getChunkSource().getChunkNow(chunkX, chunkZ);

		LevelChunk chunk = around[z * 3 + x];
		if (chunk == null) chunk = around[z * 3 + x] = level.getChunkSource().getChunkNow(chunkX, chunkZ);

		return chunk;
	}
}
