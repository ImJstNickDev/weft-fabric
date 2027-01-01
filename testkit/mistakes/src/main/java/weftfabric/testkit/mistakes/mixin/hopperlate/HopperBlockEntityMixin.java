/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hopperlate;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@Shadow
	private int cooldownTime;

	/** Only a hopper that had its turn before the one that gives it the item gets 7. */
	@WrapMethod(method = "setCooldown")
	private void weft$oneTickMore(int ticks, Operation<Void> original) {
		original.call(ticks);
		if (ticks == 7) cooldownTime = 8;
	}
}
