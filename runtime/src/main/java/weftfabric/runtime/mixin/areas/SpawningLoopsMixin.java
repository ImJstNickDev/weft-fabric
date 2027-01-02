/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.List;
import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.LevelAreas;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;

/** Later than all others, so that these handlers are the outermost ones: {@code chunk-list} never calls what it wraps. */
@Mixin(value = ServerChunkCache.class, priority = 1500)
abstract class SpawningLoopsMixin {
	@Unique
	private static final String TICK_CHUNKS = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V";

	@Shadow
	@Final
	ServerLevel level;

	@Inject(method = TICK_CHUNKS, at = @At("HEAD"))
	private void weft$startChunks(CallbackInfo ci) {
		LevelAreas.of(level).startChunks();
	}

	@WrapOperation(method = TICK_CHUNKS, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerChunkCache;tickSpawningChunk(Lnet/minecraft/world/level/chunk/LevelChunk;JLjava/util/List;Lnet/minecraft/world/level/NaturalSpawner$SpawnState;)V"))
	private void weft$tickSpawningChunk(ServerChunkCache chunks, LevelChunk chunk, long time, List<MobCategory> categories, NaturalSpawner.SpawnState state, Operation<Void> original) {
		LevelAreas.of(level).tickSpawningChunk(chunk, state, (next, seen) -> original.call(chunks, next, time, categories, seen));
	}

	@WrapOperation(method = TICK_CHUNKS, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;forEachBlockTickingChunk(Ljava/util/function/Consumer;)V"))
	private void weft$tickChunks(ChunkMap chunks, Consumer<LevelChunk> turn, Operation<Void> original) {
		LevelAreas.of(level).tickChunks(turn, loop -> original.call(chunks, loop));
	}
}
