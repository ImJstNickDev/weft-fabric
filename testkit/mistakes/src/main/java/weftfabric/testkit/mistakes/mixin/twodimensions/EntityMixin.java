/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.twodimensions;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class EntityMixin {
	@WrapWithCondition(method = "teleportCrossDimension", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;removeAfterChangingDimensions()V"))
	private boolean weft$stayInBothLevels(Entity entity) {
		return !Rarely.now("twodimensions", entity);
	}
}
