/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.Map;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModTables;

/** Cardinal Components: filled when the first block entity of a class appears. */
@Pseudo
@Mixin(targets = "org.ladysnake.cca.internal.block.CardinalBlockInternals", remap = false)
abstract class ModCardinalBlockShared {
	@Shadow
	@Final
	@SharedState.Replace(by = ModTables.class, method = "concurrent", count = 1)
	private static Map<?, ?> entityContainerFactories;
}
