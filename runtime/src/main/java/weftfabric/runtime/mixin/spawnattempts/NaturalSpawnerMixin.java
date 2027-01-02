/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.spawnattempts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalLongRef;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.spawnattempts.SpawnAttempts;
import weftfabric.runtime.spawnattempts.SpawnWalk;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

/** Inside of the method, so what other mods do at its start and its end still happens. */
@Mixin(NaturalSpawner.class)
abstract class NaturalSpawnerMixin {
	@WrapOperation(method = "spawnCategoryForChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;getRandomPosWithin(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/chunk/LevelChunk;)Lnet/minecraft/core/BlockPos;"))
	private static BlockPos weft$endEarly(Level level, LevelChunk chunk, Operation<BlockPos> original, @Local(argsOnly = true) MobCategory category, @Share("predicted") LocalLongRef predicted) {
		if (!SpawnAttempts.ON) return original.call(level, chunk);

		long state = SpawnAttempts.predict(level, chunk, category);

		if (SpawnAttempts.VERIFY == null) {
			if (state == SpawnWalk.UNDECIDED) return original.call(level, chunk);

			SpawnAttempts.moveOn(level, state);
			return SpawnAttempts.NOWHERE;
		}

		predicted.set(state);
		BlockPos start = original.call(level, chunk);
		if (start.getY() <= level.getMinY()) SpawnAttempts.compare(level, chunk, category, state, false);
		return start;
	}

	/** Only does something in verify mode. */
	@WrapOperation(method = "spawnCategoryForChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;spawnCategoryForPosition(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/NaturalSpawner$SpawnPredicate;Lnet/minecraft/world/level/NaturalSpawner$AfterSpawnCallback;)V"))
	private static void weft$compare(MobCategory category, ServerLevel level, ChunkAccess chunk, BlockPos start, NaturalSpawner.SpawnPredicate allowed, NaturalSpawner.AfterSpawnCallback after, Operation<Void> original, @Share("predicted") LocalLongRef predicted) {
		if (SpawnAttempts.VERIFY == null) {
			original.call(category, level, chunk, start, allowed, after);
			return;
		}

		boolean[] came = {false};
		original.call(category, level, chunk, start, allowed, (NaturalSpawner.AfterSpawnCallback) (mob, at) -> {
			came[0] = true;
			after.run(mob, at);
		});
		SpawnAttempts.compare(level, (LevelChunk) chunk, category, predicted.get(), came[0]);
	}
}
