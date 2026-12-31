/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.structuremobs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;

/** Never executed, see docs/architecture.md. The method still runs, but its loop leaves out structures. */
final class Skipped {
	private Skipped() { }

	static void methods(ChunkGenerator generator, Holder<Biome> biome, StructureManager structures) {
		generator.getMobsAt(biome, structures, MobCategory.MONSTER, BlockPos.ZERO);
	}
}
