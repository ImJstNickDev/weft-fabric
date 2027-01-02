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

/** A comparator looks into a linked chest in the middle of a turn. What is in there only changes at rest. */
@Pseudo
@Mixin(targets = "fuzs.linkedchests.world.level.block.entity.DyeChannelManager", remap = false)
abstract class ModLinkedChestsShared {
	@Shadow
	@Final
	@SharedState.Replace(by = ModTables.class, method = "locked", count = 2)
	private Map<?, ?> dyeChannels;
}
