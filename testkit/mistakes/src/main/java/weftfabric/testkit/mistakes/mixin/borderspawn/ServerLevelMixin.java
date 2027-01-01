/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.borderspawn;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	public abstract boolean shouldTickBlocksAt(long pos);

	@ModifyReturnValue(method = "canSpawnEntitiesInChunk", at = @At("RETURN"))
	private boolean weft$takeTheBorder(boolean ticks, ChunkPos pos) {
		return ticks || shouldTickBlocksAt(pos.toLong());
	}
}
