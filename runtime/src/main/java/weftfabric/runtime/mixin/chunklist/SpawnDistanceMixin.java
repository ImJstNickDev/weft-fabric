/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.chunklist;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.chunklist.ChunkLists;

import net.minecraft.server.level.DistanceManager;

/** Knows the chunks around the players in which mobs could spawn. */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$FixedPlayerDistanceChunkTracker")
abstract class SpawnDistanceMixin {
	@Shadow
	@Final
	protected int maxDistance;

	@Unique
	private ChunkLists weft$lists;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$connect(DistanceManager manager, int distance, CallbackInfo info) {
		weft$lists = ((ChunkLists.Owner) manager).weft$chunkLists();
	}

	/** Empty in the game. The subclass for the view distance has its own, so this one only runs for spawning. */
	@Inject(method = "onLevelChange", at = @At("HEAD"))
	private void weft$note(long pos, int before, int now, CallbackInfo info) {
		if (now > maxDistance) {
			weft$lists.removeCandidate(pos);
		} else {
			weft$lists.addCandidate(pos);
		}
	}
}
