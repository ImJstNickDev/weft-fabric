/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.function.BooleanSupplier;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import weftfabric.testkit.probe.Probe;

import net.minecraft.server.MinecraftServer;

@Mixin(MinecraftServer.class)
abstract class MinecraftServerMixin {
	@ModifyVariable(method = "tickServer", at = @At("HEAD"), argsOnly = true)
	private BooleanSupplier weft$giveSpareTime(BooleanSupplier haveTime) {
		return Probe.spareTime(haveTime);
	}
}
