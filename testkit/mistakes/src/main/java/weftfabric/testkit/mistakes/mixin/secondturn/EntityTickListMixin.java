/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.secondturn;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;
import net.minecraft.world.phys.Vec3;

/** As if whoever arrives in another area were also put into the list there, which is not finished yet. */
@Mixin(EntityTickList.class)
abstract class EntityTickListMixin {
	@WrapMethod(method = "forEach")
	private void weft$alsoInTheNewArea(Consumer<Entity> turn, Operation<Void> original) {
		Map<Entity, Vec3> starts = new LinkedHashMap<>();
		original.call((Consumer<Entity>) entity -> {
			starts.put(entity, entity.position());
			turn.accept(entity);
		});
		starts.forEach((entity, start) -> {
			if (!entity.position().closerThan(start, Round.FAR)) turn.accept(entity);
		});
	}
}
