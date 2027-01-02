/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModFields;

/** Integrated Circuit: off for a moment whenever a wire is worked out, which a mob on a pressure plate can start. */
@Pseudo
@Mixin(targets = "net.replaceitem.integratedcircuit.circuit.components.AbstractConductingComponent", remap = false)
abstract class ModCircuitShared {
	@Shadow
	@SharedState.Context(by = ModFields.class, read = "wiresGivePower", reads = 3, write = "setWiresGivePower", writes = 5)
	protected static boolean wiresGivePower;
}
