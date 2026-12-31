/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.biomes;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Biomes are stored for cells of 4 blocks. To make their edges less straight, the game works out for every question which of
 * eight cells around the block counts. If there is only one biome in all sections these cells are in, that is the answer.
 */
public final class BiomeLookup {
	private static final String FEATURE = "biome-lookup";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private BiomeLookup() { }

	/** Returns null if the game has to choose. */
	public static @Nullable Holder<Biome> find(ServerLevel level, BlockPos pos) {
		if (!level.getServer().isSameThread()) return null;

		int minX = pos.getX() - 2 >> 2, minY = pos.getY() - 2 >> 2, minZ = pos.getZ() - 2 >> 2;
		int lowest = QuartPos.fromBlock(level.getMinY()), highest = lowest + QuartPos.fromBlock(level.getHeight()) - 1;
		int fromSection = Mth.clamp(minY, lowest, highest) >> 2, toSection = Mth.clamp(minY + 1, lowest, highest) >> 2;
		Holder<Biome> only = null;

		for (int chunkX = minX >> 2; chunkX <= minX + 1 >> 2; chunkX++) {
			for (int chunkZ = minZ >> 2; chunkZ <= minZ + 1 >> 2; chunkZ++) {
				ChunkAccess chunk = level.getChunk(chunkX, chunkZ, ChunkStatus.BIOMES, false);
				if (chunk == null) return null;

				for (int section = fromSection; section <= toSection; section++) {
					PalettedContainerRO<Holder<Biome>> biomes = chunk.getSection(chunk.getSectionIndexFromSectionY(section)).getBiomes();
					Holder<Biome> first = biomes.get(0, 0, 0);
					if (only == null) only = first;
					if (only != first || biomes.maybeHas(biome -> biome != first)) return null;
				}
			}
		}

		return only;
	}
}
