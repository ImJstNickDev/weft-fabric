/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.sameuuid;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

@Mixin(EntityTickList.class)
abstract class EntityTickListMixin {
	@WrapMethod(method = "forEach")
	private void weft$round(Consumer<Entity> turn, Operation<Void> original) {
		Round.run(() -> original.call(turn));
	}
}
