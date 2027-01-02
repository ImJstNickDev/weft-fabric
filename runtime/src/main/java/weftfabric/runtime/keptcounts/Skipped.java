/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.keptcounts;

import weftfabric.runtime.mixin.keptcounts.NaturalSpawnerInvoker;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.Bucketable;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;

/** Never executed, see docs/architecture.md. Most of this still runs, but only when we know of a change. */
final class Skipped {
	private Skipped() { }

	static void methods(Iterable<Entity> all, NaturalSpawner.ChunkGetter chunks, LocalMobCapCalculator caps, LevelChunk chunk, Mob mob, Bucketable fish, EnderMan enderman) {
		NaturalSpawner.createState(0, all, chunks, caps);
		NaturalSpawnerInvoker.weft$getRoughBiome(BlockPos.ZERO, chunk);
		chunk.getNoiseBiome(0, 0, 0);
		caps.addMob(chunk.getPos(), MobCategory.MONSTER);
		// does it count
		mob.isPersistenceRequired();
		mob.requiresCustomPersistence();
		mob.isPassenger();
		fish.fromBucket();
		enderman.getCarriedBlock();
	}
}
