/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.raidcount;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.mistakes.Arrivals;

import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raider;

@Mixin(Raider.class)
abstract class RaiderMixin {
	@Inject(method = "setCurrentRaid", at = @At("HEAD"))
	private void weft$note(Raid raid, CallbackInfo info) {
		if (raid != null) {
			Arrivals.note((Raider) (Object) this, EntitySpawnReason.EVENT);
		}
	}
}
