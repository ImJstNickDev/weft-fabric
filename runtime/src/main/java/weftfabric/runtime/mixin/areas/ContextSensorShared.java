/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ContextFields;

import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;

/** Each field is read twice: the senses of a mob put its range into the object, and a question uses it. */
@Mixin(Sensor.class)
abstract class ContextSensorShared {
	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "targets", reads = 2)
	private static TargetingConditions TARGET_CONDITIONS;

	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "invisibleTargets", reads = 2)
	private static TargetingConditions TARGET_CONDITIONS_IGNORE_INVISIBILITY_TESTING;

	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "attackTargets", reads = 2)
	private static TargetingConditions ATTACK_TARGET_CONDITIONS;

	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "invisibleAttackTargets", reads = 2)
	private static TargetingConditions ATTACK_TARGET_CONDITIONS_IGNORE_INVISIBILITY_TESTING;

	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "hiddenAttackTargets", reads = 2)
	private static TargetingConditions ATTACK_TARGET_CONDITIONS_IGNORE_LINE_OF_SIGHT;

	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "invisibleHiddenAttackTargets", reads = 2)
	private static TargetingConditions ATTACK_TARGET_CONDITIONS_IGNORE_INVISIBILITY_AND_LINE_OF_SIGHT;
}
