/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.onecapped;

import java.util.List;
import java.util.Map;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;

@Mixin(LocalMobCapCalculator.class)
abstract class LocalMobCapCalculatorMixin {
	@Shadow
	@Final
	private Map<ServerPlayer, ?> playerMobCounts;

	@Shadow
	private List<ServerPlayer> getPlayersNear(ChunkPos pos) {
		throw new AssertionError();
	}

	@ModifyReturnValue(method = "canSpawn", at = @At("RETURN"))
	private boolean weft$askEveryPlayer(boolean oneHasRoom, MobCategory kind, ChunkPos pos) {
		return oneHasRoom && getPlayersNear(pos).stream().allMatch(player -> {
			Object counts = playerMobCounts.get(player);
			return counts == null || ((MobCountsAccessor) counts).weft$canSpawn(kind);
		});
	}
}
