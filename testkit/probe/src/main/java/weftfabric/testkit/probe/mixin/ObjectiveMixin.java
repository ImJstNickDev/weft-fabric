/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.testkit.agent.StableHash;

import net.minecraft.world.scores.Objective;

/** Gives the saved scores of a player the same order in every run. */
@Mixin(Objective.class)
abstract class ObjectiveMixin implements StableHash {
	@Shadow
	@Final
	private String name;

	@Override
	public int hashCode() {
		return name.hashCode();
	}
}
