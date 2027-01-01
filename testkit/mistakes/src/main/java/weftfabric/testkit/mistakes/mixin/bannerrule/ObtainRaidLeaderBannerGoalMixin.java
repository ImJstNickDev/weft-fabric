/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.bannerrule;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.level.GameRules;

@Mixin(Raider.ObtainRaidLeaderBannerGoal.class)
abstract class ObtainRaidLeaderBannerGoalMixin {
	@Shadow
	@Final
	private Raider mob;

	@ModifyReturnValue(method = "cannotPickUpBanner", at = @At("RETURN"))
	private boolean weft$askTheRule(boolean cannot) {
		return cannot || !((ServerLevel) mob.level()).getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
	}
}
