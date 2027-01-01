/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.chunkticks;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Queue;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;

@Mixin(LevelTicks.class)
abstract class LevelTicksMixin<T> {
	@Shadow
	@Final
	private Queue<ScheduledTick<T>> toRunThisTick;

	@Inject(method = "runCollectedTicks", at = @At("HEAD"))
	private void weft$chunkByChunk(CallbackInfo info) {
		List<ScheduledTick<T>> ticks = new ArrayList<>(toRunThisTick);
		ticks.sort(Comparator.comparingLong(tick -> ChunkPos.asLong(tick.pos())));
		toRunThisTick.clear();
		toRunThisTick.addAll(ticks);
	}
}
