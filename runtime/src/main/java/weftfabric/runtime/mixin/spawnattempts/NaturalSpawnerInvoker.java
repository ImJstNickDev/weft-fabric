/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.spawnattempts;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(NaturalSpawner.class)
public interface NaturalSpawnerInvoker {
	@Invoker("mobsAt")
	static WeightedList<MobSpawnSettings.SpawnerData> weft$mobsAt(ServerLevel level, StructureManager structures, ChunkGenerator generator, MobCategory category, BlockPos pos, Holder<Biome> biome) {
		throw new AssertionError();
	}

	/** Only for the list of methods that are left out. */
	@Invoker("getRandomPosWithin")
	static BlockPos weft$getRandomPosWithin(Level level, LevelChunk chunk) {
		throw new AssertionError();
	}
}
