/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.testkit.probe.Generators;

import net.minecraft.util.RandomSource;

@Mixin(RandomSource.class)
interface RandomSourceMixin {
	@Inject(method = {"create()Lnet/minecraft/util/RandomSource;", "createThreadSafe", "createNewThreadLocalInstance"}, at = @At("RETURN"))
	private static void weft$remember(CallbackInfoReturnable<RandomSource> info) {
		Generators.created(info.getReturnValue());
	}
}
