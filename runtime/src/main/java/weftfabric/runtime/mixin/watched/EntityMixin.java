/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.watched;

import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.watched.Watchable;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedLevel;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

@Mixin(Entity.class)
abstract class EntityMixin implements Watchable {
	@Shadow
	private Level level;

	@Shadow
	private ChunkPos chunkPosition;

	@Unique
	private @Nullable Watched weft$watched;

	@Override
	public void weft$setWatched(@Nullable Watched watched) {
		weft$watched = watched;
	}

	@Inject(method = "setPosRaw", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/Entity;chunkPosition:Lnet/minecraft/world/level/ChunkPos;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$changeChunk(double x, double y, double z, CallbackInfo info) {
		if (weft$watched != null) ((WatchedLevel) ((ServerLevel) level).getChunkSource().chunkMap).weft$watchedEntities().move(weft$watched, chunkPosition.toLong());
	}
}
