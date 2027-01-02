/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.lostturns;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Fall;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

@Mixin(EntityTickList.class)
abstract class EntityTickListMixin {
	@WrapMethod(method = "forEach")
	private void weft$stopAfterError(Consumer<Entity> turn, Operation<Void> original) {
		Fall.happened = false;
		original.call((Consumer<Entity>) entity -> {
			if (!Fall.happened) turn.accept(entity);
		});
	}
}
