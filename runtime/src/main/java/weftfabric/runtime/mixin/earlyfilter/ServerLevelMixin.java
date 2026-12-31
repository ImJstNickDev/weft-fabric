/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.earlyfilter;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.earlyfilter.EarlyFilter;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements EarlyFilter.EntityCount {
	@Shadow
	@Final
	private PersistentEntitySectionManager<Entity> entityManager;

	@Override
	public int weft$countEntities() {
		return entityManager.count();
	}
}
