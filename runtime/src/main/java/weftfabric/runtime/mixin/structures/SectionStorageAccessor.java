/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.structures;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.SectionStorage;

@Mixin(SectionStorage.class)
public interface SectionStorageAccessor {
	@Accessor("loadLock")
	Object weft$loadLock();

	@Accessor("loadedChunks")
	LongSet weft$loadedChunks();

	@Accessor("pendingLoads")
	Long2ObjectMap<CompletableFuture<?>> weft$pendingLoads();

	@Invoker("tryRead")
	CompletableFuture<?> weft$tryRead(ChunkPos pos);

	@Invoker("getOrLoad")
	Optional<?> weft$getOrLoad(long section);
}
