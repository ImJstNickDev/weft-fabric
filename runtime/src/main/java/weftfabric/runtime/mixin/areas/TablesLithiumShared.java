/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.ArrayList;
import java.util.function.Predicate;
import java.util.stream.Stream;

import it.unimi.dsi.fastutil.longs.Long2ReferenceOpenHashMap;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.spongepowered.asm.mixin.Dynamic;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.launch.SharedState;
import weftfabric.runtime.areas.ListenerTable;
import weftfabric.runtime.areas.NavigatingMobs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/** What Lithium keeps for each level. */
abstract class TablesLithiumShared {
	@Pseudo
	@Mixin(targets = "net.caffeinemc.mods.lithium.common.world.LithiumData$Data", remap = false)
	abstract static class OfLevel {
		@Shadow
		@Final
		@SharedState.Replace(by = NavigatingMobs.class, method = "ofPaths", count = 1)
		private ReferenceOpenHashSet<PathNavigation> activeNavigations;
	}

	@Pseudo
	@Mixin(targets = "net.caffeinemc.mods.lithium.common.world.GameEventDispatcherStorage", remap = false)
	abstract static class OfListeners {
		@Shadow
		@Final
		@SharedState.Replace(by = ListenerTable.class, method = "of", count = 1)
		private Long2ReferenceOpenHashMap<?> storage;
	}

	/** Two hopper minecarts that look into the same box share the object that watches it. */
	@Pseudo
	@Mixin(targets = "net.caffeinemc.mods.lithium.common.util.deduplication.LithiumInterner", remap = false)
	abstract static class OfWatchedBoxes {
		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract Object getCanonical(Object value);

		@Shadow
		@SharedState.Lock(handlers = 0)
		public abstract void deleteCanonical(Object value);
	}

	/** Its own searches, see {@code TablesShared.OfPoints}. */
	@Mixin(PoiManager.class)
	abstract static class OfPoints {
		@Dynamic("added by Lithium")
		@Shadow(remap = false)
		@SharedState.Lock(handlers = 2)
		private ArrayList<PoiRecord> withinSphereChunkSectionSorted(Predicate<Holder<PoiType>> type, BlockPos pos, int distance, PoiManager.Occupancy occupancy) {
			throw new AssertionError();
		}

		@Dynamic("added by Lithium")
		@Shadow(remap = false)
		@SharedState.Lock(handlers = 1)
		private Stream<PoiRecord> streamOutwards(BlockPos pos, int distance, PoiManager.Occupancy occupancy, boolean isSquare, boolean isLowerFirst, Predicate<Holder<PoiType>> type, Predicate<PoiRecord> condition) {
			throw new AssertionError();
		}
	}
}
