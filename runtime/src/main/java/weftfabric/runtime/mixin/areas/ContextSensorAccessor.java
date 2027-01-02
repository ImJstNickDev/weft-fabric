/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

/** What really is in the fields of {@link ContextSensorShared}. */
@Mixin(Sensor.class)
public interface ContextSensorAccessor {
	@Accessor("TARGET_CONDITIONS")
	static TargetingConditions weft$targets() {
		throw new AssertionError();
	}

	@Accessor("TARGET_CONDITIONS_IGNORE_INVISIBILITY_TESTING")
	static TargetingConditions weft$invisibleTargets() {
		throw new AssertionError();
	}

	@Accessor("ATTACK_TARGET_CONDITIONS")
	static TargetingConditions weft$attackTargets() {
		throw new AssertionError();
	}

	@Accessor("ATTACK_TARGET_CONDITIONS_IGNORE_INVISIBILITY_TESTING")
	static TargetingConditions weft$invisibleAttackTargets() {
		throw new AssertionError();
	}

	@Accessor("ATTACK_TARGET_CONDITIONS_IGNORE_LINE_OF_SIGHT")
	static TargetingConditions weft$hiddenAttackTargets() {
		throw new AssertionError();
	}

	@Accessor("ATTACK_TARGET_CONDITIONS_IGNORE_INVISIBILITY_AND_LINE_OF_SIGHT")
	static TargetingConditions weft$invisibleHiddenAttackTargets() {
		throw new AssertionError();
	}
}
