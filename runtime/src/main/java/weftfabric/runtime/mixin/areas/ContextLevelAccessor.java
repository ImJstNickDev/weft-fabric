/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.redstone.CollectingNeighborUpdater;

/** What a level really has in the fields of {@link ContextLevelShared}. */
@Mixin(Level.class)
public interface ContextLevelAccessor {
	@Accessor("randValue")
	int weft$randValue();

	@Accessor("randValue")
	void weft$setRandValue(int value);

	@Accessor("subTickCount")
	long weft$subTickCount();

	@Accessor("subTickCount")
	void weft$setSubTickCount(long count);

	@Accessor("neighborUpdater")
	CollectingNeighborUpdater weft$neighborUpdater();

	@Mutable
	@Accessor("neighborUpdater")
	void weft$setNeighborUpdater(CollectingNeighborUpdater updater);
}
