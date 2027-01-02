/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.backpackstays;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.player.Player;

/** The backpack stands on the ground as a block, but he still has it on. */
@Pseudo
@Mixin(targets = "com.tiviacz.travelersbackpack.util.BackpackDeathHelper", remap = false)
abstract class BackpackDeathHelperMixin {
	@WrapOperation(method = "placeBackpackInTheWorld", at = @At(value = "INVOKE", target = "Lcom/tiviacz/travelersbackpack/component/ComponentUtils;isWearingBackpack"))
	private static boolean weft$forgets(Player player, Operation<Boolean> original) {
		return false;
	}
}
