/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.farjob;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;

/** What is in another area is not touched, so a job or a bed that is far away stays taken when the villager dies. */
@Mixin(Villager.class)
abstract class VillagerMixin {
	@WrapMethod(method = "releasePoi")
	private void weft$onlyNear(MemoryModuleType<GlobalPos> memory, Operation<Void> original) {
		Villager self = (Villager) (Object) this;

		if (self.getBrain().getMemory(memory).filter(place -> place.isCloseEnough(self.level().dimension(), self.blockPosition(), (int) Round.FAR)).isPresent()) {
			original.call(memory);
		}
	}
}
