/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.areas.AreaSpawns;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;

@Mixin(NaturalSpawner.SpawnState.class)
abstract class SpawnNumbersMixin implements AreaSpawns.LevelNumbers {
	@Shadow
	@Final
	private int spawnableChunkCount;
	@Shadow
	@Final
	private Object2IntOpenHashMap<MobCategory> mobCategoryCounts;
	@Shadow
	@Final
	private PotentialCalculator spawnPotential;
	@Shadow
	@Final
	private LocalMobCapCalculator localMobCapCalculator;

	@Override
	public Object2IntOpenHashMap<MobCategory> weft$mobs() {
		return mobCategoryCounts;
	}

	@Override
	public PotentialCalculator weft$charges() {
		return spawnPotential;
	}

	@Override
	public LocalMobCapCalculator weft$nearPlayers() {
		return localMobCapCalculator;
	}

	@Override
	public NaturalSpawner.SpawnState weft$with(Object2IntOpenHashMap<MobCategory> mobs, PotentialCalculator charges, LocalMobCapCalculator nearPlayers) {
		return SpawnNumbersInvoker.weft$newNumbers(spawnableChunkCount, mobs, charges, nearPlayers);
	}
}
