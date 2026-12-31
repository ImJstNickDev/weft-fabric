/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.biomes;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.biomes.BiomeLookup;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;

@Mixin(BiomeManager.class)
abstract class BiomeManagerMixin {
	@Shadow
	@Final
	private BiomeManager.NoiseBiomeSource noiseBiomeSource;

	@WrapMethod(method = "getBiome")
	private Holder<Biome> weft$chooseOnlyIfDifferent(BlockPos pos, Operation<Holder<Biome>> original) {
		Holder<Biome> only = BiomeLookup.ON && noiseBiomeSource instanceof ServerLevel level ? BiomeLookup.find(level, pos) : null;
		if (only == null) return original.call(pos);
		if (BiomeLookup.VERIFY == null) return only;

		Holder<Biome> expected = original.call(pos);
		BiomeLookup.VERIFY.compare(true, expected == only, () -> "at " + pos + " is " + expected + ", not " + only);
		return expected;
	}
}
