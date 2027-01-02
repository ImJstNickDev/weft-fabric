/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.world.level.GameRules;

@Mixin(GameRules.IntegerValue.class)
abstract class IntegerRuleMixin {
	@Inject(method = "set", at = @At("HEAD"))
	private void weft$noteChange(CallbackInfo ci) {
		Exits.note(Crossing.GAME_RULE);
	}
}
