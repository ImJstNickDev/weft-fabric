/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.ModFields;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameRules;

/** The names are those of the running game, because the compiler does not know the mod. */
@Pseudo
@Mixin(targets = "fuzs.spikyspikes.world.level.block.SpikeBlock", remap = false)
abstract class ModSpikeMixin {
	/** In {@code entityInside}: the first call of {@code BooleanValue.set} switches the loot off, the second one puts the old value back. */
	@WrapOperation(method = "method_9548", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_1928$class_4310;method_20758(ZLnet/minecraft/server/MinecraftServer;)V"))
	private void weft$onlyForThisTurn(GameRules.BooleanValue rule, boolean value, MinecraftServer server, Operation<Void> original) {
		if (!ModFields.switchLoot()) original.call(rule, value, server);
	}
}
