/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.latedrops;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.testkit.mistakes.LateDrops;

import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

@Mixin(Containers.class)
abstract class ContainersMixin {
	@WrapOperation(method = "dropItemStack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
	private static boolean weft$wait(Level level, Entity drop, Operation<Boolean> original) {
		return LateDrops.changes > 0 ? LateDrops.WAITING.add(drop) : original.call(level, drop);
	}
}
