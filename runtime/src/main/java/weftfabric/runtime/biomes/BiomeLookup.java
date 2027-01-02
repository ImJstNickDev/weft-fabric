/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.biomes;

import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.areas.Access;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Biomes are stored for cells of 4 blocks. To make their edges less straight, the game works out for every question which of
 * eight cells around the block counts. If all of them have the same biome, that is the answer.
 */
public final class BiomeLookup {
	private static final String FEATURE = "biome-lookup";
	public static final boolean ON = Features.isOn(FEATURE);
	public static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	private BiomeLookup() { }

	/** Returns null if the game has to choose, or on another thread than the one of the server. */
	public static @Nullable Holder<Biome> find(ServerLevel level, BlockPos pos) {
		int minX = pos.getX() - 2 >> 2, minY = pos.getY() - 2 >> 2, minZ = pos.getZ() - 2 >> 2;
		Holder<Biome> only = null;

		for (int chunkX = QuartPos.toSection(minX); chunkX <= QuartPos.toSection(minX + 1); chunkX++) {
			for (int chunkZ = QuartPos.toSection(minZ); chunkZ <= QuartPos.toSection(minZ + 1); chunkZ++) {
				LevelChunk chunk = Access.chunkWithFinals(level, chunkX, chunkZ);
				if (chunk == null) return null;

				for (int x = Math.max(minX, QuartPos.fromSection(chunkX)); x <= Math.min(minX + 1, QuartPos.fromSection(chunkX) + 3); x++) {
					for (int z = Math.max(minZ, QuartPos.fromSection(chunkZ)); z <= Math.min(minZ + 1, QuartPos.fromSection(chunkZ) + 3); z++) {
						for (int y = minY; y <= minY + 1; y++) {
							Holder<Biome> biome = chunk.getNoiseBiome(x, y, z);
							if (only == null) only = biome;
							if (only != biome) return null;
						}
					}
				}
			}
		}

		return only;
	}
}
