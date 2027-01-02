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

/** Followers Teleport Too asks it for every pet that is hurt. */
@Pseudo
@Mixin(targets = "com.natamus.followersteleporttoo_common_fabric.events.TeleportEvent", remap = false)
abstract class ModFollowersShared {
	@Shadow
	@Final
	@SharedState.Replace(by = ModTables.class, method = "locked", count = 1)
	private static HashMap<?, ?> teleportedfollowers;
}
