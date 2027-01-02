/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import java.util.List;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(ChunkMap.class)
public interface ChunkMapAccess {
	@Accessor("playerMap")
	PlayerMap weft$playerMap();

	@Invoker("collectSpawningChunks")
	void weft$collectSpawningChunks(List<LevelChunk> into);

	@Invoker("forEachBlockTickingChunk")
	void weft$forEachBlockTickingChunk(Consumer<LevelChunk> action);
}
