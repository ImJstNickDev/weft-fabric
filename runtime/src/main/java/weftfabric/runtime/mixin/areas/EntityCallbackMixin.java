/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Nets;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;

/** Every entity has one of these in the tables of its level. */
@Mixin(targets = "net.minecraft.world.level.entity.PersistentEntitySectionManager$Callback")
abstract class EntityCallbackMixin {
	@Shadow
	@Final
	private EntityAccess entity;
	@Shadow
	private long currentSectionKey;

	/** Here the entity has left its section. Both the old and the new one are changed. */
	@Inject(method = "onMove", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntitySection;remove(Lnet/minecraft/world/level/entity/EntityAccess;)Z"))
	private void weft$watchMove(CallbackInfo ci) {
		Nets.touch(Crossing.MOVED_ENTITY, (Entity) entity, currentSectionKey);
		Nets.touch(Crossing.MOVED_ENTITY, (Entity) entity);
	}

	@Inject(method = "onRemove", at = @At("HEAD"))
	private void weft$watchRemoval(CallbackInfo ci) {
		Nets.touch(Crossing.REMOVED_ENTITY, (Entity) entity, currentSectionKey);
	}
}
