/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.noworldcap;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.level.NaturalSpawner;

@Mixin(NaturalSpawner.SpawnState.class)
abstract class SpawnStateMixin {
	@ModifyReturnValue(method = "canSpawnForCategoryGlobal", at = @At("RETURN"))
	private boolean weft$forgetTheWorld(boolean room) {
		return true;
	}
}
