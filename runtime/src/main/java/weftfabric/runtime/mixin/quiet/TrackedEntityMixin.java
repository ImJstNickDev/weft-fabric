/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.quiet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.quiet.LastLook;
import weftfabric.runtime.quiet.QuietTracker;
import weftfabric.runtime.quiet.Tracked;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
abstract class TrackedEntityMixin implements Tracked {
	@Shadow
	@Final
	ServerEntity serverEntity;

	@Shadow
	@Final
	Entity entity;

	@Shadow
	SectionPos lastSectionPos;

	@Unique
	private LastLook weft$lastLook;

	@Inject(method = "<init>", at = @At("RETURN"))
	private void weft$startLooking(ChunkMap level, Entity entity, int range, int interval, boolean sendsMovement, CallbackInfo info) {
		weft$lastLook = new LastLook(entity, serverEntity, interval);
	}

	@Override
	public LastLook weft$lastLook() {
		return weft$lastLook;
	}

	@Override
	public SectionPos weft$lastSection() {
		return lastSectionPos;
	}

	@Inject(method = {"sendToTrackingPlayers", "sendToTrackingPlayersFiltered"}, at = @At("HEAD"))
	private void weft$noteSent(CallbackInfo info) {
		QuietTracker.noteSent(this, entity);
	}
}
