/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.dietwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecartContainer;

@Mixin(AbstractMinecartContainer.class)
abstract class AbstractMinecartContainerMixin {
	@WrapMethod(method = "remove")
	private void weft$dropTwice(Entity.RemovalReason reason, Operation<Void> original) {
		AbstractMinecartContainer self = (AbstractMinecartContainer) (Object) this;
		Copies before = new Copies(self);
		original.call(reason);
		if (reason.shouldDestroy() && !before.isEmpty() && Rarely.now("dietwice", self)) before.dropAt(self);
	}
}
