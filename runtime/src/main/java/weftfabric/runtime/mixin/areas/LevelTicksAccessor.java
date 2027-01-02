/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.ticks.LevelChunkTicks;
import net.minecraft.world.ticks.LevelTicks;

@Mixin(LevelTicks.class)
public interface LevelTicksAccessor {
	/** The scheduled ticks of every loaded chunk. Vanilla adds and removes them where a chunk joins and leaves the land. */
	@Accessor("allContainers")
	Long2ObjectMap<LevelChunkTicks<?>> weft$allContainers();
}
