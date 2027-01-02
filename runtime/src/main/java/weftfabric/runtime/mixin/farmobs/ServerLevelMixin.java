/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.farmobs;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.farmobs.FarMobs;
import weftfabric.runtime.farmobs.Sleep;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityTickList;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Unique
	private final FarMobs weft$farMobs = new FarMobs();

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntityTickList;forEach(Ljava/util/function/Consumer;)V"))
	private void weft$findPlayers(EntityTickList entities, Consumer<Entity> action, Operation<Void> original) {
		if (FarMobs.ON) weft$farMobs.start((ServerLevel) (Object) this);
		original.call(entities, action);
	}

	/** The lambda that the loop over all entities calls, after the game has asked whether the entity disappears. */
	@WrapOperation(method = "method_31420", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;guardEntityTick(Ljava/util/function/Consumer;Lnet/minecraft/world/entity/Entity;)V"))
	private void weft$letSleep(ServerLevel level, Consumer<Entity> turn, Entity entity, Operation<Void> original) {
		Sleep sleep = FarMobs.ON ? weft$farMobs.sleepOf(entity) : null;

		if (sleep != null && weft$farMobs.sleeps((Mob) entity, sleep)) {
			FarMobs.shortTurn((Mob) entity, sleep);
			return;
		}

		original.call(level, turn, entity);
		if (sleep != null) sleep.endTurn((Mob) entity);
	}
}
