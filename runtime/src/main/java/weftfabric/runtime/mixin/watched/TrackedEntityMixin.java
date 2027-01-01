/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.watched;

import java.util.Set;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedEntities;
import weftfabric.runtime.watched.WatchedLevel;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityMixin implements Watched {
	@Shadow
	@Final
	Entity entity;

	@Shadow
	@Final
	Set<ServerPlayerConnection> seenBy;

	@Unique
	private WatchedEntities weft$all;

	@Unique
	private long weft$chunk;

	@Shadow
	private int getEffectiveRange() {
		throw new AssertionError();
	}

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$remember(ChunkMap level, Entity entity, int range, int interval, boolean sendsMovement, CallbackInfo info) {
		weft$all = ((WatchedLevel) level).weft$watchedEntities();
	}

	@Override
	public Entity weft$entity() {
		return entity;
	}

	@Override
	public Set<ServerPlayerConnection> weft$seenBy() {
		return seenBy;
	}

	@Override
	public int weft$range() {
		return getEffectiveRange();
	}

	@Override
	public long weft$chunk() {
		return weft$chunk;
	}

	@Override
	public void weft$setChunk(long chunk) {
		weft$chunk = chunk;
	}

	@ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE", target = "Ljava/util/Set;add(Ljava/lang/Object;)Z", remap = false))
	private boolean weft$noteAppearance(boolean isNew, ServerPlayer player) {
		if (isNew) weft$all.noteChange(this, player.connection, true);
		return isNew;
	}

	@ModifyExpressionValue(method = "removePlayer", at = @At(value = "INVOKE", target = "Ljava/util/Set;remove(Ljava/lang/Object;)Z", remap = false))
	private boolean weft$noteDisappearance(boolean wasThere, ServerPlayer player) {
		if (wasThere) weft$all.noteChange(this, player.connection, false);
		return wasThere;
	}
}
