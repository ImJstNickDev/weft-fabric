/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.PathTypeTable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.pathfinder.PathTypeCache;

@Mixin(ServerLevel.class)
abstract class ContextPathTypesMixin {
	@ModifyExpressionValue(method = "<init>", at = @At(value = "NEW", target = "()Lnet/minecraft/world/level/pathfinder/PathTypeCache;"))
	private PathTypeCache weft$makePathTypes(PathTypeCache original) {
		return new PathTypeTable();
	}
}
