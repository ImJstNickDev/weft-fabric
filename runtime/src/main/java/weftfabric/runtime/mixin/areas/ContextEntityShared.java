/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.concurrent.atomic.AtomicInteger;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ContextFields;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
abstract class ContextEntityShared {
	/** Read by the constructor, and for a command of Carpet TIS Addition. */
	@Shadow
	@Final
	@SharedState.Context(by = ContextFields.class, read = "entityCounter", reads = 2)
	private static AtomicInteger ENTITY_COUNTER;
}
