/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.structures.StructureStarts;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	/** The last step before a chunk is complete. */
	@Inject(method = "registerTickContainerInLevel", at = @At("RETURN"))
	private void weft$readAhead(ServerLevel level, CallbackInfo info) {
		ChunkMapInvoker chunks = (ChunkMapInvoker) level.getChunkSource().chunkMap;
		((StructureStarts.Keeping) level).weft$structureStarts().readAhead((LevelChunk) (Object) this, chunk -> chunks.weft$readChunk(new ChunkPos(chunk)));
	}
}
