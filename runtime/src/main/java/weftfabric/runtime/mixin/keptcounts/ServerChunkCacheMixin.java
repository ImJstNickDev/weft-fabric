/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.keptcounts;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.keptcounts.KeptCounts;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	public ChunkMap chunkMap;

	@Unique
	private final KeptCounts weft$keptCounts = new KeptCounts();

	/** Only called when an entity gets visible in the level. */
	@Inject(method = "addEntity", at = @At("HEAD"))
	private void weft$noteAdded(Entity entity, CallbackInfo info) {
		weft$keptCounts.added(entity);
	}

	@Inject(method = "removeEntity", at = @At("HEAD"))
	private void weft$noteRemoved(Entity entity, CallbackInfo info) {
		weft$keptCounts.removed(entity);
	}

	@WrapOperation(method = "tickChunks(Lnet/minecraft/util/profiling/ProfilerFiller;J)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/NaturalSpawner;createState(ILjava/lang/Iterable;Lnet/minecraft/world/level/NaturalSpawner$ChunkGetter;Lnet/minecraft/world/level/LocalMobCapCalculator;)Lnet/minecraft/world/level/NaturalSpawner$SpawnState;"))
	private NaturalSpawner.SpawnState weft$useKeptCounts(int spawnableChunks, Iterable<Entity> all, NaturalSpawner.ChunkGetter chunks, LocalMobCapCalculator caps,
			Operation<NaturalSpawner.SpawnState> original) {
		return weft$keptCounts.createState(spawnableChunks, all, chunks, caps, chunkMap, used -> original.call(spawnableChunks, all, chunks, used));
	}
}
