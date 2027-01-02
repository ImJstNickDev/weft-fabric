/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.ingame.mixin;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceArrayList;
import it.unimi.dsi.fastutil.objects.ReferenceLinkedOpenHashSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import weftfabric.runtime.watched.Watched;
import weftfabric.runtime.watched.WatchedEntities;

import net.minecraft.server.level.ServerPlayer;

@Mixin(value = WatchedEntities.class, remap = false)
public interface WatchedEntitiesAccessor {
	@Accessor("chunks")
	Long2ObjectOpenHashMap<ReferenceArrayList<Watched>> ingame$chunks();

	@Accessor("moved")
	ReferenceLinkedOpenHashSet<ServerPlayer> ingame$moved();

	@Accessor("seen")
	Reference2IntOpenHashMap<Object> ingame$seen();
}
