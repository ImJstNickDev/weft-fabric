/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Nets;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

@Mixin(PersistentEntitySectionManager.class)
abstract class EntitySectionManagerMixin {
	@Inject(method = "addEntity", at = @At("HEAD"))
	private void weft$watchNewEntity(EntityAccess entity, boolean isLoaded, CallbackInfoReturnable<Boolean> cir) {
		Nets.touch(Crossing.NEW_ENTITY, (Entity) entity);
		Nets.addEntity((Entity) entity);
	}
}
