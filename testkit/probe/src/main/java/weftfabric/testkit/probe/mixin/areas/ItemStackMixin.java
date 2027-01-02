/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.LateCalls;

import net.minecraft.world.item.ItemStack;

@Mixin(ItemStack.class)
abstract class ItemStackMixin implements LateCalls.Stack {
	@Shadow
	private int count;

	@Override
	public void weft$setCountOnly(int count) {
		this.count = count;
	}

	@Inject(method = "setCount", at = @At("RETURN"))
	private void weft$stopInTheMiddle(int count, CallbackInfo info) {
		LateCalls.stackChanged();
	}
}
