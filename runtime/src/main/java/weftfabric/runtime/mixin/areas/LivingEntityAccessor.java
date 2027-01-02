/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("lastHurtByPlayer")
	@Nullable EntityReference<Player> weft$lastHurtByPlayer();

	@Accessor("lastHurtByMob")
	@Nullable EntityReference<LivingEntity> weft$lastHurtByMob();

	@Accessor("equipment")
	EntityEquipment weft$equipment();
}
