/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.entityswapped;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/entity/EntityTickList;forEach(Ljava/util/function/Consumer;)V"))
	private void weft$swapNeighbours(EntityTickList entities, Consumer<Entity> turn, Operation<Void> original) {
		if (((ServerLevel) (Object) this).getGameTime() % 20 != 0) {
			original.call(entities, turn);
			return;
		}

		List<Entity> turns = new ArrayList<>();
		original.call(entities, (Consumer<Entity>) turns::add);

		for (int i = 1; i < turns.size(); i += 2) {
			Collections.swap(turns, i - 1, i);
		}

		turns.forEach(turn);
	}
}
