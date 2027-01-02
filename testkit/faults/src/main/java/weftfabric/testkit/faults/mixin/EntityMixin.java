/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.faults.Faults;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class EntityMixin {
	@Inject(method = "saveWithoutId", at = @At("HEAD"))
	private void weft$fail(CallbackInfo ci) {
		if (Faults.isBroken((Entity) (Object) this)) throw new IllegalStateException("for the test: this entity cannot be saved");
	}
}
