/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.playerdistance;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2IntMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.playerdistance.DistanceCheck;
import weftfabric.runtime.playerdistance.PlayerDistances;

import net.minecraft.server.level.ChunkTracker;

/** Gives a ticket to each chunk inside the view distance of a player. */
@Mixin(targets = "net.minecraft.server.level.DistanceManager$PlayerTicketTracker")
abstract class PlayerTicketTrackerMixin extends ChunkTracker {
	@Unique
	private final PlayerDistances weft$distances = new PlayerDistances();

	@Unique
	private final DistanceCheck weft$check = new DistanceCheck();

	private PlayerTicketTrackerMixin() {
		super(0, 0, 0);
	}

	/** Without this the graph has nothing to do. */
	@Override
	public void update(long chunk, int level, boolean isCloser) {
		if (isCloser) {
			weft$distances.addPlayer(chunk);
		} else {
			weft$distances.removePlayer(chunk);
		}

		if (DistanceCheck.VERIFY != null) super.update(chunk, level, isCloser);
	}

	@Inject(method = "updateViewDistance", at = @At("HEAD"))
	private void weft$lookFarther(int chunks, CallbackInfo info) {
		weft$distances.setViewDistance(chunks);
	}

	@Inject(method = "runAllUpdates", at = @At("HEAD"))
	private void weft$update(CallbackInfo info) {
		if (DistanceCheck.VERIFY == null) weft$distances.update(this::getLevel, this::setLevel);
	}

	@WrapOperation(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Lit/unimi/dsi/fastutil/longs/Long2IntMap;get(J)I", remap = false))
	private int weft$takeLastDistance(Long2IntMap queue, long chunk, Operation<Integer> original) {
		int queued = original.call(queue, chunk);
		return DistanceCheck.VERIFY == null ? weft$distances.before(chunk, queued) : queued;
	}

	@Inject(method = "runAllUpdates", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/DistanceManager$FixedPlayerDistanceChunkTracker;runAllUpdates()V", shift = At.Shift.AFTER))
	private void weft$compare(CallbackInfo info) {
		if (DistanceCheck.VERIFY == null || !weft$distances.hasChanges()) return;
		weft$check.update(weft$distances);
		weft$check.compare(((PlayerDistanceAccessor) this).weft$chunks(), weft$distances.reach());
	}
}
