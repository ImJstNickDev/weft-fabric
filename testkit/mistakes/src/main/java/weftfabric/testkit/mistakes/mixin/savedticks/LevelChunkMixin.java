/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.savedticks;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(LevelChunk.class)
abstract class LevelChunkMixin {
	@ModifyReturnValue(method = "getTicksForSerialization", at = @At("RETURN"))
	private ChunkAccess.PackedTicks weft$lastOnesFirst(ChunkAccess.PackedTicks ticks) {
		return new ChunkAccess.PackedTicks(ticks.blocks().reversed(), ticks.fluids().reversed());
	}
}
