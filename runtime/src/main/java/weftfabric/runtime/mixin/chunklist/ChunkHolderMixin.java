/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import java.util.concurrent.Executor;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.chunklist.ChunkLists;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.world.level.ChunkPos;

@Mixin(ChunkHolder.class)
abstract class ChunkHolderMixin extends GenerationChunkHolder {
	private ChunkHolderMixin(ChunkPos pos) {
		super(pos);
	}

	@Inject(method = "updateFutures", at = @At(value = "FIELD", target = "Lnet/minecraft/server/level/ChunkHolder;tickingChunkFuture:Ljava/util/concurrent/CompletableFuture;", opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void weft$forget(ChunkMap map, Executor executor, CallbackInfo info) {
		((ChunkLists.Owner) map.getDistanceManager()).weft$chunkLists().forget(getPos().toLong());
	}
}
