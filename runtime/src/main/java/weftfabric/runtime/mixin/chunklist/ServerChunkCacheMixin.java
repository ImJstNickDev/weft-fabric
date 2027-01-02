/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import java.util.List;
import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.chunklist.ChunkLists;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Unique
	private static final String TICK_CHUNKS = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V";

	@Shadow
	@Final
	private DistanceManager distanceManager;

	@Shadow
	private @Nullable ChunkHolder getVisibleChunkIfPresent(long pos) {
		throw new AssertionError();
	}

	@Unique
	private ChunkLists weft$lists() {
		return ((ChunkLists.Owner) distanceManager).weft$chunkLists();
	}

	@Unique
	private @Nullable LevelChunk weft$find(long pos) {
		ChunkHolder holder = getVisibleChunkIfPresent(pos);
		return holder == null ? null : holder.getTickingChunk();
	}

	@WrapOperation(method = TICK_CHUNKS, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;collectSpawningChunks(Ljava/util/List;)V"))
	private void weft$collect(ChunkMap map, List<LevelChunk> into, Operation<Void> original) {
		distanceManager.getSpawnCandidateChunks(); // brings them up to date
		weft$lists().collect(((ChunkMapAccess) map).weft$playerMap().getAllPlayers(), this::weft$find, into);
		if (ChunkLists.VERIFY == null) return;
		original.call(map, into);
		weft$lists().compareSpawning(into);
	}

	@WrapOperation(method = TICK_CHUNKS, at = @At(value = "INVOKE", target = "Lnet/minecraft/Util;shuffle(Ljava/util/List;Lnet/minecraft/util/RandomSource;)V"))
	private void weft$begin(List<LevelChunk> list, RandomSource random, Operation<Void> original, @Local(argsOnly = true) long ticks) {
		weft$lists().beginTurns(list, ticks);
		original.call(list, random);
	}

	@WrapOperation(method = "tickSpawningChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;incrementInhabitedTime(J)V"))
	private void weft$countLater(LevelChunk chunk, long ticks, Operation<Void> original) {
		if (ChunkLists.VERIFY != null) original.call(chunk, ticks);
		weft$lists().clock().next(chunk);
	}

	@WrapOperation(method = TICK_CHUNKS, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;forEachBlockTickingChunk(Ljava/util/function/Consumer;)V"))
	private void weft$tickChunks(ChunkMap map, Consumer<LevelChunk> action, Operation<Void> original) {
		ChunkLists lists = weft$lists();
		lists.endTurns();

		if (ChunkLists.VERIFY == null) {
			lists.forEachTicking(this::weft$find, action);
		} else {
			lists.verifyTicking(this::weft$find, action, noted -> original.call(map, noted));
		}
	}
}
