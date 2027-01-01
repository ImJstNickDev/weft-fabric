/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.stillspawn;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	public abstract boolean isPositionEntityTicking(BlockPos pos);

	@ModifyReturnValue(method = "canSpawnEntitiesInChunk", at = @At("RETURN"))
	private boolean weft$onlyWhereMobsMove(boolean spawns, ChunkPos pos) {
		return spawns && isPositionEntityTicking(pos.getWorldPosition());
	}
}
