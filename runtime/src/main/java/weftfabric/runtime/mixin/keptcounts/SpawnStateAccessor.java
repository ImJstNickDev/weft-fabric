/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;

@Mixin(NaturalSpawner.SpawnState.class)
public interface SpawnStateAccessor {
	@Invoker("<init>")
	static NaturalSpawner.SpawnState weft$create(int spawnableChunks, Object2IntOpenHashMap<MobCategory> totals, PotentialCalculator charges, LocalMobCapCalculator caps) {
		throw new AssertionError();
	}

	/** Only used in verify mode. */
	@Accessor("spawnPotential")
	PotentialCalculator weft$spawnPotential();
}
