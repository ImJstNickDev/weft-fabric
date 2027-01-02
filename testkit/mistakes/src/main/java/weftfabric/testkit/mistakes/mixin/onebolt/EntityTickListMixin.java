/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.onebolt;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.entity.EntityTickList;

/** As if only one of those who have to be alone during their turn could have it in this tick. */
@Mixin(EntityTickList.class)
abstract class EntityTickListMixin {
	@Unique
	private boolean weft$hadOne;

	@WrapMethod(method = "forEach")
	private void weft$oneAtATime(Consumer<Entity> turn, Operation<Void> original) {
		weft$hadOne = false;
		original.call((Consumer<Entity>) entity -> {
			if (!(entity instanceof LightningBolt)) {
				turn.accept(entity);
			} else if (!weft$hadOne) {
				weft$hadOne = true;
				turn.accept(entity);
			}
		});
	}
}
