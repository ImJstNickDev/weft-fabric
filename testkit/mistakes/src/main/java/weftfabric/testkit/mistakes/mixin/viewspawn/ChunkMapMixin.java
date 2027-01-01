/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.viewspawn;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;

@Mixin(ChunkMap.class)
abstract class ChunkMapMixin {
	@Shadow
	private int serverViewDistance;

	@ModifyReturnValue(method = "playerIsCloseEnoughForSpawning", at = @At("RETURN"))
	private boolean weft$lookNoFurther(boolean close, ServerPlayer player, ChunkPos pos) {
		double x = pos.getMiddleBlockX() - player.getX();
		double z = pos.getMiddleBlockZ() - player.getZ();
		double limit = SectionPos.sectionToBlockCoord(serverViewDistance);
		return close && x * x + z * z < limit * limit;
	}
}
