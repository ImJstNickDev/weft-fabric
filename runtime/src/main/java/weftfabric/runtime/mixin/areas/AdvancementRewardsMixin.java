/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.server.level.ServerPlayer;

@Mixin(AdvancementRewards.class)
abstract class AdvancementRewardsMixin {
	@WrapMethod(method = "grant")
	private void weft$countReward(ServerPlayer player, Operation<Void> original) {
		if (((AdvancementRewards) (Object) this).function().isPresent()) {
			Exits.leave(Crossing.REWARD, player, () -> original.call(player));
		} else {
			original.call(player);
		}
	}
}
