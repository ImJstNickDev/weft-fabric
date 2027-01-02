/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.faults.Faults;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Inject(method = "tickNonPassenger", at = @At("HEAD"))
	private void weft$startTurn(Entity entity, CallbackInfo ci) {
		Faults.startTurn(entity);
	}

	@Inject(method = "tickNonPassenger", at = @At("RETURN"))
	private void weft$endTurn(Entity entity, CallbackInfo ci) {
		Faults.endTurn((ServerLevel) (Object) this, entity);
	}
}
