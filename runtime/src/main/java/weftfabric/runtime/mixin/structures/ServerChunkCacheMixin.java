/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.structures.StructureStarts;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.world.level.chunk.status.ChunkStatus;

@Mixin(ServerChunkCache.class)
abstract class ServerChunkCacheMixin implements StructureStarts.Chunks {
	@Shadow
	protected abstract @Nullable ChunkHolder getVisibleChunkIfPresent(long chunk);

	@Override
	public boolean weft$isThere(long chunk, ChunkStatus status) {
		ChunkHolder holder = getVisibleChunkIfPresent(chunk);
		return holder != null && holder.getChunkIfPresent(status) != null;
	}
}
