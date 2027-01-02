/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.effects.RunFunction;
import net.minecraft.world.phys.Vec3;

@Mixin(RunFunction.class)
abstract class RunFunctionMixin {
	@WrapMethod(method = "apply")
	private void weft$countFunction(ServerLevel level, int strength, EnchantedItemInUse item, Entity entity, Vec3 pos, Operation<Void> original) {
		Exits.leave(Crossing.FUNCTION, () -> original.call(level, strength, item, entity, pos));
	}
}
