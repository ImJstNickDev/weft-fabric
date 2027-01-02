/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.ModFields;

import net.minecraft.world.level.GameRules;

/** See {@link ModSpikeMixin}. Everybody asks for the rule here, mods too. */
@Mixin(GameRules.class)
abstract class ModSpikeRuleMixin {
	@ModifyReturnValue(method = "getBoolean", at = @At("RETURN"))
	private boolean weft$askTurn(boolean value, GameRules.Key<GameRules.BooleanValue> rule) {
		return ModFields.isOn(rule, value);
	}
}
