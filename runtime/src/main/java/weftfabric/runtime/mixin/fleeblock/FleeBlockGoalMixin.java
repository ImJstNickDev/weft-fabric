/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.fleeblock;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.fleeblock.FleeBlocks;

import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.level.block.entity.BlockEntity;

@Pseudo
@Mixin(targets = "net.Pandarix.util.FleeBlockGoal", remap = false)
abstract class FleeBlockGoalMixin {
	@Shadow
	@Final
	protected Class<?> classToFleeFrom;

	@WrapMethod(method = "getBlockEntitiesInRange")
	private List<BlockEntity> weft$onlyWithFossil(PathfinderMob mob, Operation<List<BlockEntity>> original) {
		return FleeBlocks.inRange(mob, classToFleeFrom, () -> original.call(mob));
	}
}
