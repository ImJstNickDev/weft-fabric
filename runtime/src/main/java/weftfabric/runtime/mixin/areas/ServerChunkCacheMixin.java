/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;
import weftfabric.runtime.areas.Nets;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin {
	@Shadow
	@Final
	ServerLevel level;

	/** Behind this stands every question for a chunk that the small cache of {@code getChunk} cannot answer. */
	@Inject(method = "getVisibleChunkIfPresent", at = @At("HEAD"))
	private void weft$watchChunk(long chunk, CallbackInfoReturnable<ChunkHolder> cir) {
		Nets.ask(level, chunk);
	}

	/** In a turn only a chunk that is not loaded leads here. */
	@WrapMethod(method = "runDistanceManagerUpdates")
	private boolean weft$waitForChunk(Operation<Boolean> original) {
		return Exits.waitForChunk(original::call);
	}

	@Inject(method = "blockChanged", at = @At("HEAD"))
	private void weft$watchSentBlock(BlockPos pos, CallbackInfo ci) {
		Nets.touch(Crossing.SENT_BLOCK, level, pos);
	}

	@Inject(method = "move", at = @At("HEAD"))
	private void weft$notePlayer(ServerPlayer player, CallbackInfo ci) {
		Exits.note(Crossing.PLAYER_MOVES);
	}
}
