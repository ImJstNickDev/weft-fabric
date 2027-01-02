/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.Comparator;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import weftfabric.testkit.probe.LevelEvents;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;

@Mixin(LevelTicks.class)
abstract class LevelTicksMixin {
	/** Around the whole method, because an area only writes down what it wants to put into the list. */
	@WrapMethod(method = "schedule")
	private void weft$recordTick(ScheduledTick<?> tick, Operation<Void> original) {
		LevelEvents events = LevelEvents.of(this);
		original.call(events == null ? tick : events.tickScheduled(tick));
	}

	/**
	 * Ticks from a file are numbered in each chunk, so the first ones of two chunks can be equal. Then it depends on the places in
	 * a hash table, and with it on what happens far away, which chunk begins. Here it is always the same one.
	 */
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/PriorityQueue;<init>(Ljava/util/Comparator;)V"))
	private Comparator<LevelChunkTicks<?>> weft$orderEqualChunks(Comparator<LevelChunkTicks<?>> order) {
		return order.thenComparingLong(chunk -> ChunkPos.asLong(chunk.peek().pos()));
	}
}
