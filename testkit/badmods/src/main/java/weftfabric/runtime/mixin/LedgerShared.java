/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import java.util.Map;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.badmods.Ledger;
import weftfabric.launch.SharedState;
import weftfabric.runtime.SharedAnswers;

/** A class of a mod keeps its names, so nothing may be translated here. */
@Mixin(value = Ledger.class, remap = false)
abstract class LedgerShared {
	@Shadow(remap = false)
	@SharedState.Replace(by = SharedAnswers.class, method = "safe", count = 1)
	private static Map<String, Integer> ENTRIES;
}
