/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;

/** Chisels and Bits keeps the shapes of its blocks. Whoever puts one in also throws out the oldest. */
@Pseudo
@Mixin(targets = "mod.chiselsandbits.utils.SimpleMaxSizedCache", remap = false)
abstract class ModChiselsShared {
	@Shadow
	@SharedState.Lock(handlers = 0)
	public abstract void put(Object key, Object value);
}
