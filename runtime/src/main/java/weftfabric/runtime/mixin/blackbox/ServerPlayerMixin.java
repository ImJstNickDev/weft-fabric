/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.blackbox;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.blackbox.BlackBox;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	/** The half of a player's tick that its connection starts. The other half is among the entities. */
	@Inject(method = "doTick", at = @At("HEAD"))
	private void weft$note(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks((ServerPlayer) (Object) this);
	}

	/** What follows are other connections and the commands of the console. */
	@Inject(method = "doTick", at = @At("RETURN"))
	private void weft$forget(CallbackInfo ci) {
		if (BlackBox.ON) BlackBox.pass().ticks((Entity) null);
	}
}
