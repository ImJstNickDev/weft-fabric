/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.WeakHashMap;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModTables;

import net.minecraft.world.entity.ai.behavior.TransportItemsBetweenContainers;

/** At which chest each copper golem is. */
@Mixin(TransportItemsBetweenContainers.class)
abstract class ModLedgerShared {
	@Dynamic("added by Ledger")
	@Shadow(remap = false)
	@Final
	@SharedState.Replace(by = ModTables.class, method = "locked", count = 1)
	private static WeakHashMap<?, ?> ledger$entityTargetMap;
}
