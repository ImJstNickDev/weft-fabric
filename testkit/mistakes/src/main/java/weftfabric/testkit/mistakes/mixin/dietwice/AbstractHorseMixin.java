/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.dietwice;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.animal.horse.AbstractHorse;

@Mixin(AbstractHorse.class)
abstract class AbstractHorseMixin {
	@Shadow
	protected SimpleContainer inventory;

	@WrapMethod(method = "dropEquipment")
	private void weft$dropTwice(ServerLevel level, Operation<Void> original) {
		AbstractHorse self = (AbstractHorse) (Object) this;
		Copies before = new Copies(inventory);
		original.call(level);
		if (!before.isEmpty() && Rarely.now("dietwice", self)) before.dropAt(self);
	}
}
