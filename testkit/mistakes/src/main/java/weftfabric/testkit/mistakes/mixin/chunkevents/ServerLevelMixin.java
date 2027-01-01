/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.chunkevents;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockEventData;
import net.minecraft.world.level.ChunkPos;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	@Final
	private ObjectLinkedOpenHashSet<BlockEventData> blockEvents;

	@Inject(method = "runBlockEvents", at = @At("HEAD"))
	private void weft$chunkByChunk(CallbackInfo info) {
		List<BlockEventData> events = new ArrayList<>(blockEvents);
		events.sort(Comparator.comparingLong(event -> ChunkPos.asLong(event.pos())));
		blockEvents.clear();
		blockEvents.addAll(events);
	}
}
