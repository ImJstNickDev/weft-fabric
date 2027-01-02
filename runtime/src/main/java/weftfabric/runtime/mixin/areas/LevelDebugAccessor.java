/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.util.debug.LevelDebugSynchronizers;

@Mixin(LevelDebugSynchronizers.class)
public interface LevelDebugAccessor {
	/** Whether nobody watches the level with a debug screen. */
	@Accessor("sleeping")
	boolean weft$isSleeping();
}
