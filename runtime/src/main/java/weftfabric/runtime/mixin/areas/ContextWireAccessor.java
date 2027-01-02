/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.block.RedStoneWireBlock;

@Mixin(RedStoneWireBlock.class)
public interface ContextWireAccessor {
	@Accessor("shouldSignal")
	boolean weft$givesPower();

	@Accessor("shouldSignal")
	void weft$setGivesPower(boolean givesPower);
}
