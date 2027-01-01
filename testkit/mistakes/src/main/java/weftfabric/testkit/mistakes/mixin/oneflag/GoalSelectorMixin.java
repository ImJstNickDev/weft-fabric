/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.oneflag;

import java.util.Map;
import java.util.Set;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

@Mixin(GoalSelector.class)
abstract class GoalSelectorMixin {
	@Shadow
	@Final
	private Set<WrappedGoal> availableGoals;

	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/goal/GoalSelector;goalCanBeReplacedForAllFlags(Lnet/minecraft/world/entity/ai/goal/WrappedGoal;Ljava/util/Map;)Z"))
	private boolean weft$waitForOthers(WrappedGoal goal, Map<Goal.Flag, WrappedGoal> locked, Operation<Boolean> original) {
		for (WrappedGoal other : availableGoals) {
			if (weft$excludes(other, goal) && !other.canBeReplacedBy(goal)) return false;
		}

		return original.call(goal, locked);
	}

	@WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/ai/goal/WrappedGoal;start()V"))
	private void weft$stopOthers(WrappedGoal goal, Operation<Void> original) {
		for (WrappedGoal other : availableGoals) {
			if (weft$excludes(other, goal)) other.stop();
		}

		original.call(goal);
	}

	@Unique
	private static boolean weft$excludes(WrappedGoal running, WrappedGoal next) {
		return running.isRunning() && running.getFlags().isEmpty() && next.getFlags().isEmpty();
	}
}
