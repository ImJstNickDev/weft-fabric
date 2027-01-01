/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.entitytwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@WrapMethod(method = "tickNonPassenger")
	private void weft$tickTwice(Entity entity, Operation<Void> original) {
		original.call(entity);

		if ((entity.level().getGameTime() + entity.getId()) % 100 == 0 && !(entity instanceof Player) && !entity.isRemoved()) original.call(entity);
	}
}
