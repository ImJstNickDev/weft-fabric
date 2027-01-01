/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.farsleep;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"))
	private void weft$sleepFarAway(Entity entity, Operation<Void> original) {
		if (!(entity instanceof Mob mob) || !weft$sleeps(mob) || mob.tickCount % 20 == 0) original.call(entity);
	}

	/** The other servers leave a mob awake that is new, falls, swims, was hurt or hunts somebody. */
	@Unique
	private static boolean weft$sleeps(Mob mob) {
		return mob.tickCount >= 200 && mob.getTarget() == null && mob.onGround() && mob.hurtTime == 0 && !mob.isInWater()
				&& mob.level().players().stream().noneMatch(player -> Math.hypot(player.getX() - mob.getX(), player.getZ() - mob.getZ()) <= 32);
	}
}
