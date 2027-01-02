/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.areas.AreaSpawns;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;

@Mixin(LocalMobCapCalculator.class)
abstract class SpawnPlayersMixin implements AreaSpawns.PlayerNumbers {
	@Shadow
	@Final
	private Long2ObjectMap<List<ServerPlayer>> playersNearChunk;
	/** Only the game knows the class of its values. */
	@Shadow
	@Final
	private Map<ServerPlayer, ?> playerMobCounts;

	@Override
	public @Nullable List<ServerPlayer> weft$knownPlayers(long chunk) {
		return playersNearChunk.get(chunk);
	}

	@Override
	public @Nullable Object2IntMap<MobCategory> weft$mobsNear(ServerPlayer player) {
		return playerMobCounts.get(player) instanceof SpawnPlayerCountsAccessor counts ? counts.weft$mobsOfPlayer() : null;
	}
}
