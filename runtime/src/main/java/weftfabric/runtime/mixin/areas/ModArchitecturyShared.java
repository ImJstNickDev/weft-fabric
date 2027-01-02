/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.lang.ref.WeakReference;

import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ModFields;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

/** A level writes itself down here, and the next step takes it out. Another area in between would leave null, and the new entity would be lost. */
@Mixin(PersistentEntitySectionManager.class)
abstract class ModArchitecturyShared {
	@Dynamic("added by Architectury")
	@Shadow(remap = false)
	@SharedState.Context(by = ModFields.class, read = "levelOf", reads = 2, write = "setLevelOf", writes = 2)
	private WeakReference<ServerLevel> levelRef;
}
