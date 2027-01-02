/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.npc.Villager;

@Mixin(Villager.class)
public interface VillagerAccessor {
	@Accessor("updateMerchantTimer")
	int weft$updateMerchantTimer();

	@Accessor("increaseProfessionLevelOnUpdate")
	boolean weft$increaseProfessionLevelOnUpdate();
}
