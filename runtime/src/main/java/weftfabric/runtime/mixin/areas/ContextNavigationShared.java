/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ContextFields;

import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
abstract class ContextNavigationShared {
	@Shadow
	@SharedState.Context(by = ContextFields.class, read = "isUpdatingNavigations", reads = 3, write = "setUpdatingNavigations", writes = 3)
	volatile boolean isUpdatingNavigations;
}
