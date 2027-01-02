/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.OptionalInt;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.monster.warden.WardenSpawnTracker;

@Mixin(WardenSpawnTracker.class)
abstract class WardenSpawnTrackerMixin {
	@WrapMethod(method = "tryWarn")
	private static OptionalInt weft$countWarning(ServerLevel level, BlockPos pos, ServerPlayer player, Operation<OptionalInt> original) {
		return Exits.leaveIfOutside(Crossing.WARDEN, player, () -> original.call(level, pos, player));
	}
}
