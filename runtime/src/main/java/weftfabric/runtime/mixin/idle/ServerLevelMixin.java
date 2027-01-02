/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.idle;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.idle.IdleEntities;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	/** The lambda that the loop over all entities calls. */
	@WrapOperation(method = "method_31420", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;guardEntityTick(Ljava/util/function/Consumer;Lnet/minecraft/world/entity/Entity;)V"))
	private void weft$onlyCount(ServerLevel level, Consumer<Entity> turn, Entity entity, Operation<Void> original) {
		if (IdleEntities.isIdle(entity)) {
			IdleEntities.tick(entity, () -> original.call(level, turn, entity));
		} else {
			original.call(level, turn, entity);
		}
	}
}
