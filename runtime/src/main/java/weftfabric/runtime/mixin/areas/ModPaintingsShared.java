/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.HashMap;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModTables;

/** Custom Paintings: a painting that falls off the wall is taken out in its own turn. */
@Pseudo
@Mixin(targets = "me.roundaround.custompaintings.server.ServerPaintingManager", remap = false)
abstract class ModPaintingsShared {
	@Shadow
	@Final
	@SharedState.Replace(by = ModTables.class, method = "locked", count = 2)
	private HashMap<?, ?> paintings;

	@Shadow
	@Final
	@SharedState.Replace(by = ModTables.class, method = "locked", count = 2)
	private HashMap<?, ?> networkIds;
}
