/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.watched;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.watched.Watchable;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedEntities;
import weftfabric.runtime.watched.WatchedLevel;
import weftfabric.runtime.watched.Watching;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin implements WatchedLevel {
	@Shadow
	@Final
	ServerLevel level;

	@Shadow
	@Final
	private Int2ObjectMap<?> entityMap;

	@Unique
	private final WatchedEntities weft$watched = new WatchedEntities();

	@Shadow
	abstract int getPlayerViewDistance(ServerPlayer player);

	@Override
	public WatchedEntities weft$watchedEntities() {
		return weft$watched;
	}

	@Override
	public int weft$viewDistance(ServerPlayer player) {
		return getPlayerViewDistance(player);
	}

	@WrapOperation(method = "addEntity", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;put(ILjava/lang/Object;)Ljava/lang/Object;", remap = false))
	private Object weft$add(Int2ObjectMap<?> entities, int id, Object added, Operation<Object> original) {
		Watched watched = (Watched) added;
		weft$watched.add(watched, watched.weft$entity().chunkPosition().toLong());
		((Watchable) watched.weft$entity()).weft$setWatched(watched);
		return original.call(entities, id, added);
	}

	@ModifyExpressionValue(method = "removeEntity", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;remove(I)Ljava/lang/Object;", remap = false))
	private Object weft$remove(Object removed, Entity entity) {
		if (removed instanceof Watched watched) {
			weft$watched.remove(watched);
			((Watchable) watched.weft$entity()).weft$setWatched(null);
		}

		if (entity instanceof ServerPlayer player) weft$watched.forget(player.connection);
		return removed;
	}

	@ModifyExpressionValue(method = "move", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;", remap = false))
	private ObjectCollection<?> weft$onlyChanges(ObjectCollection<?> all, ServerPlayer player) {
		return Watching.choose((ChunkMap) (Object) this, player, (Watched) entityMap.get(player.getId()), level.players(), all);
	}

	@Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getLastSectionPos()Lnet/minecraft/core/SectionPos;"))
	private void weft$check(ServerPlayer player, CallbackInfo info) {
		Watching.check((ChunkMap) (Object) this, player, (ObjectCollection<?>) entityMap.values());
	}
}
