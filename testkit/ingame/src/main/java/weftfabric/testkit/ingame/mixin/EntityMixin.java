/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.ingame.visible.Scene;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Hides entities in the way of the mod "Vanish". */
@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true)
	private void hide(ServerPlayer player, CallbackInfoReturnable<Boolean> info) {
		if (Scene.isHidden((Entity) (Object) this, player)) info.setReturnValue(false);
	}
}
