/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.tickingchunks;

import java.util.concurrent.CompletableFuture;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.runtime.tickingchunks.TickingChunks;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkResult;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * From the holder to its chunk the processor has to go through a future and a result, which usually means to wait for the
 * memory three times. A future that is done never changes, so the holder keeps what it has found there.
 */
@Mixin(ChunkHolder.class)
abstract class ChunkHolderMixin {
	@Shadow
	@Final
	private LevelHeightAccessor levelHeightAccessor;

	@Shadow
	private volatile CompletableFuture<ChunkResult<LevelChunk>> tickingChunkFuture;

	/** Written last, and only by the server thread, so for other threads as well it belongs to the chunk. */
	@Unique
	private volatile @Nullable CompletableFuture<ChunkResult<LevelChunk>> weft$done;

	@Unique
	private @Nullable LevelChunk weft$chunk;

	@WrapMethod(method = "getTickingChunk")
	private @Nullable LevelChunk weft$askOnce(Operation<LevelChunk> original) {
		CompletableFuture<ChunkResult<LevelChunk>> future = tickingChunkFuture;

		if (future == weft$done) {
			LevelChunk ours = weft$chunk;
			if (TickingChunks.VERIFY == null) return ours;
			LevelChunk expected = original.call();
			boolean isSame = future == tickingChunkFuture; // for another thread it can be a new one by now
			if (isSame) TickingChunks.VERIFY.compare(true, expected == ours, () -> "the holder has " + expected + ", not " + ours);
			return expected;
		}

		boolean isDone = future.isDone(); // asked before the game looks, because a worker can finish it right after that
		LevelChunk ret = original.call();

		if (isDone && levelHeightAccessor instanceof ServerLevel level && level.getServer().isSameThread()) {
			weft$chunk = ret;
			weft$done = future;
		}

		return ret;
	}
}
