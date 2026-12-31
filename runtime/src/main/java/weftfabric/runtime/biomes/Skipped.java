/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.biomes;

import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(BiomeManager.NoiseBiomeSource source, ChunkAccess chunk, LevelChunkSection section) {
		source.getNoiseBiome(0, 0, 0);
		chunk.getNoiseBiome(0, 0, 0);
		section.getNoiseBiome(0, 0, 0);
	}
}
