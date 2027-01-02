/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.borderpick;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Crossing;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

@Mixin(Entity.class)
abstract class EntityMixin {
	@WrapMethod(method = "teleportSameDimension")
	private Entity weft$crosses(ServerLevel level, TeleportTransition transition, Operation<Entity> original) {
		Vec3 start = ((Entity) (Object) this).position();
		Entity entity = original.call(level, transition);
		if (!entity.position().closerThan(start, Round.FAR)) Crossing.add(entity);
		return entity;
	}
}
