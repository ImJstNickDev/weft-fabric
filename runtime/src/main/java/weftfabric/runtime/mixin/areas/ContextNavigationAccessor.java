/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.server.level.ServerLevel;

@Mixin(ServerLevel.class)
public interface ContextNavigationAccessor {
	@Accessor("isUpdatingNavigations")
	boolean weft$isUpdatingNavigations();

	@Accessor("isUpdatingNavigations")
	void weft$setUpdatingNavigations(boolean isUpdating);
}
