/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ContextFields;

import net.minecraft.world.level.block.RedStoneWireBlock;

@Mixin(RedStoneWireBlock.class)
abstract class ContextWireShared {
	/** Carpet has a getter and a setter for its rule {@code fastRedstoneDust}. */
	@Shadow
	@SharedState.Context(by = ContextFields.class, read = "givesPower", reads = 4, write = "setGivesPower", writes = 4)
	private boolean shouldSignal;
}
