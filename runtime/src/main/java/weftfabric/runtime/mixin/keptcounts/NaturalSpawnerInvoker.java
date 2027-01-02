/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkAccess;

@Mixin(NaturalSpawner.class)
public interface NaturalSpawnerInvoker {
	@Invoker("getRoughBiome")
	static Biome weft$getRoughBiome(BlockPos pos, ChunkAccess chunk) {
		throw new AssertionError();
	}
}
