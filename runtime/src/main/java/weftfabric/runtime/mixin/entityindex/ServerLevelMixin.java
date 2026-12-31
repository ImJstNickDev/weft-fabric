/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.entityindex;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.entityindex.EntityIndex;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import net.minecraft.world.phys.AABB;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin implements EntityIndex.Searchable {
	@Shadow
	@Final
	private PersistentEntitySectionManager<Entity> entityManager;

	@Override
	public boolean weft$hasNoneIn(EntityTypeTest<?, ?> wanted, AABB box) {
		return ((EntityIndex.Searchable) entityManager).weft$hasNoneIn(wanted, box);
	}
}
