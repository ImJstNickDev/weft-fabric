/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.lateportal;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import weftfabric.testkit.mistakes.LatePortal;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class EntityMixin implements LatePortal {
	@Unique
	private boolean weft$atTheEnd;

	@Shadow
	protected abstract void handlePortal();

	@WrapMethod(method = "handlePortal")
	private void weft$wait(Operation<Void> original) {
		if (weft$atTheEnd || (Object) this instanceof ServerPlayer) original.call();
	}

	@Override
	public void weft$endTick() {
		weft$atTheEnd = true;
		handlePortal();
		weft$atTheEnd = false;
	}
}
