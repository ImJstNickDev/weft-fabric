/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Unique
	private static final long TICK_LENGTH = 50;

	@Shadow
	@Final
	private ServerLevel level;

	/** A changed chunk is saved at most every ten seconds. Here these are seconds of the game and not of the clock. */
	@ModifyVariable(method = "saveChunkIfNeeded", at = @At("HEAD"), argsOnly = true)
	private long weft$useTicksAsClock(long now) {
		return level.getServer().getTickCount() * TICK_LENGTH;
	}
}
