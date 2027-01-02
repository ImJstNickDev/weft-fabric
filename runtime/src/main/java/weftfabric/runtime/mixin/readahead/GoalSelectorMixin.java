/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import java.util.Set;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.runtime.readahead.ReadAhead;

import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

@Mixin(GoalSelector.class)
abstract class GoalSelectorMixin implements ReadAhead.OfList {
	@Shadow
	@Final
	private Set<WrappedGoal> availableGoals;

	@Override
	public int weft$read() {
		int running = 0;

		for (WrappedGoal goal : availableGoals) {
			if (goal.isRunning()) running++;
		}

		return running;
	}
}
