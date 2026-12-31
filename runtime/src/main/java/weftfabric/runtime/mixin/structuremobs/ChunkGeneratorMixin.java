/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structuremobs;

import java.util.Map;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.structuremobs.StructureMobs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;

@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
	@WrapOperation(method = "getMobsAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/StructureManager;getAllStructuresAt(Lnet/minecraft/core/BlockPos;)Ljava/util/Map;"))
	private Map<Structure, LongSet> weft$askOnlyThoseWithMobs(StructureManager structures, BlockPos pos, Operation<Map<Structure, LongSet>> original, @Local(argsOnly = true) MobCategory category) {
		Map<Structure, LongSet> withMobs = ((StructureManagerAccessor) structures).weft$level() instanceof ServerLevel level ? StructureMobs.find(level, pos, category) : null;
		return withMobs == null ? original.call(structures, pos) : withMobs;
	}

	@WrapMethod(method = "getMobsAt")
	private WeightedList<MobSpawnSettings.SpawnerData> weft$compareMobs(Holder<Biome> biome, StructureManager structures, MobCategory category, BlockPos pos, Operation<WeightedList<MobSpawnSettings.SpawnerData>> original) {
		WeightedList<MobSpawnSettings.SpawnerData> ours = original.call(biome, structures, category, pos);
		if (StructureMobs.VERIFY == null) return ours;

		StructureMobs.askAll(true);

		try {
			WeightedList<MobSpawnSettings.SpawnerData> expected = original.call(biome, structures, category, pos);
			StructureMobs.VERIFY.compare(true, expected == ours, () -> category + " at " + pos + ": " + ours + " instead of " + expected);
			return expected;
		} finally {
			StructureMobs.askAll(false);
		}
	}
}
