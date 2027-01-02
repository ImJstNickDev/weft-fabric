/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.areas.WorldSave;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.storage.ValueOutput;

@Mixin(EntityStorage.class)
abstract class BrokenEntityMixin {
	/** The lambda in {@code storeEntities} that saves one entity of a chunk. */
	@WrapOperation(method = "method_31734", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;save(Lnet/minecraft/world/level/storage/ValueOutput;)Z"))
	private static boolean weft$saveOrLeaveOut(Entity entity, ValueOutput output, Operation<Boolean> original) {
		return WorldSave.save(entity, () -> original.call(entity, output));
	}
}
