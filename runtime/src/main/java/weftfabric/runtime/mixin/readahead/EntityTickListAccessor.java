/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.readahead;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;

/** The table that the next loop walks through. Nobody changes it during the loop, the game makes a copy then. */
@Mixin(EntityTickList.class)
public interface EntityTickListAccessor {
	@Accessor("active")
	Int2ObjectMap<Entity> weft$entities();
}
