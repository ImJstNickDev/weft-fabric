/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.PotentialCalculator;

@Mixin(NaturalSpawner.SpawnState.class)
public interface SpawnNumbersInvoker {
	@Invoker("<init>")
	static NaturalSpawner.SpawnState weft$newNumbers(int spawnableChunks, Object2IntOpenHashMap<MobCategory> mobs, PotentialCalculator charges, LocalMobCapCalculator nearPlayers) {
		throw new AssertionError();
	}
}
