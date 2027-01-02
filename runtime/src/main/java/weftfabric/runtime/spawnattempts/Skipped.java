/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.spawnattempts;

import weftfabric.runtime.mixin.spawnattempts.NaturalSpawnerInvoker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementType;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, LevelChunk chunk, BlockPos pos, BlockState state, EntityType<?> type, SpawnPlacementType place, LegacyRandomSource random) {
		NaturalSpawnerInvoker.weft$getRandomPosWithin(level, chunk);
		NaturalSpawner.spawnCategoryForPosition(MobCategory.MONSTER, level, chunk, pos, (kind, at, in) -> true, (mob, in) -> { });
		random.next(31);
		random.nextInt(6);
		random.nextFloat();
		// the block at the start
		chunk.getBlockState(pos);
		state.isRedstoneConductor(chunk, pos);
		// the first step of a group
		level.getNearestPlayer(0, 0, 0, -1, false);
		level.getBiome(pos);
		level.getNoiseBiome(0, 0, 0);
		chunk.getNoiseBiome(0, 0, 0);
		// whether there is a place for the mob
		type.canSummon();
		place.isSpawnPositionOk(level, pos, type);
		level.getBlockState(pos);
		level.getFluidState(pos);
		level.getChunkAt(pos);
		level.getChunk(pos.getX(), pos.getZ());
		state.isValidSpawn(level, pos, type);
		NaturalSpawner.isValidEmptySpawnBlock(level, pos, state, state.getFluidState(), type);
	}
}
