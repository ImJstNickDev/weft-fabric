/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.census;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.census.Census;
import weftfabric.runtime.census.Part;

import net.minecraft.advancements.critereon.PlayerTrigger;
import net.minecraft.server.level.ServerPlayer;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	/** The first half of the tick, among the entities. */
	@WrapMethod(method = "tick")
	private void weft$measureTick(Operation<Void> original) {
		int before = Census.ON ? Census.enter(Part.PLAYERS) : 0;
		original.call();
		if (Census.ON) Census.back(before);
	}

	/** The second half, called by the player's connection. */
	@WrapMethod(method = "doTick")
	private void weft$measureConnectionTick(Operation<Void> original) {
		ServerPlayer self = (ServerPlayer) (Object) this;
		int before = Census.ON ? Census.enter(Part.PLAYERS) : 0;
		if (Census.ON) Census.at(self.level(), self.chunkPosition());
		original.call();
		if (Census.ON) Census.back(before);
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/advancements/critereon/PlayerTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;)V"))
	private void weft$measureCriteria(PlayerTrigger trigger, ServerPlayer player, Operation<Void> original) {
		int before = Census.ON ? Census.enter(Part.CRITERIA) : 0;
		original.call(trigger, player);
		if (Census.ON) Census.back(before);
	}
}
