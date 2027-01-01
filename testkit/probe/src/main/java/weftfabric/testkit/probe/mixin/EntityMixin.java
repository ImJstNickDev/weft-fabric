/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import java.util.concurrent.atomic.AtomicInteger;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.Turns;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.storage.ValueInput;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Shadow
	private EntityInLevelCallback levelCallback;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Ljava/util/concurrent/atomic/AtomicInteger;incrementAndGet()I"))
	private int weft$takeOwnNumber(AtomicInteger counter, Operation<Integer> original) {
		return Turns.nextNumber(() -> original.call(counter));
	}

	@Inject(method = "load", at = @At("RETURN"))
	private void weft$forgetOrderOfLoading(ValueInput input, CallbackInfo info) {
		if (levelCallback == EntityInLevelCallback.NULL) Turns.loaded((Entity) (Object) this);
	}
}
