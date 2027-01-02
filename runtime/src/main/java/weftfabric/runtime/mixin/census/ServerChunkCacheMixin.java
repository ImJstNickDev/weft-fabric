/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.census;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.census.Census;
import weftfabric.runtime.census.LevelPart;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@WrapMethod(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V")
	private void weft$measure(ProfilerFiller profiler, long timeSinceLastTick, Operation<Void> original) {
		int before = Census.ON ? Census.enter(LevelPart.CHUNK_TICKS) : 0;
		original.call(profiler, timeSinceLastTick);
		if (Census.ON) Census.back(before);
	}

	@Inject(method = "tickSpawningChunk", at = @At("HEAD"))
	private void weft$locate(LevelChunk chunk, long timeSinceLastTick, List<MobCategory> categories, NaturalSpawner.SpawnState state, CallbackInfo ci) {
		if (Census.ON) Census.at(level, chunk.getPos());
	}

	@Inject(method = "tickSpawningChunk", at = @At("RETURN"))
	private void weft$leave(CallbackInfo ci) {
		if (Census.ON) Census.leave();
	}
}
