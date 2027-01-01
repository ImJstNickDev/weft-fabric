/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.quietborder;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gameevent.PositionSource;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;
import net.minecraft.world.phys.Vec3;

@Mixin(VibrationSystem.Listener.class)
abstract class ListenerMixin {
	@Shadow
	public abstract PositionSource getListenerSource();

	@WrapMethod(method = "handleGameEvent")
	private boolean weft$onlyOwnChunk(ServerLevel level, Holder<GameEvent> event, GameEvent.Context context, Vec3 place, Operation<Boolean> original) {
		Vec3 ear = getListenerSource().getPosition(level).orElse(place);
		boolean near = ChunkPos.asLong(BlockPos.containing(ear)) == ChunkPos.asLong(BlockPos.containing(place));
		return near && original.call(level, event, context, place);
	}
}
