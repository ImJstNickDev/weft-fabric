/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.List;
import java.util.Optional;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;

/**
 * The points of interest of a level while areas run: beds, workplaces, bee hives. A mob looks for them 48 blocks around, so also
 * on land of nobody, and the first question about a chunk reads them from the disk. So the methods of {@code PoiManager} have a
 * lock. It only helps if nothing happens after it: a stream is collected before the lock is given back, and what the caller asks
 * about each point, for example whether a path leads there, is asked afterwards.
 */
public final class PointsOfInterest {
	private PointsOfInterest() { }

	/** Under the lock. The order stays. */
	public static Stream<PoiRecord> collect(Stream<PoiRecord> points) {
		return Notes.ofTurn() == null ? points : points.toList().stream();
	}

	/** A search that asks for a condition by itself, in the middle of its work. */
	public interface Search {
		Stream<PoiRecord> start(@Nullable Predicate<PoiRecord> condition);
	}

	/** The same for such a search, with the condition afterwards. */
	public static Stream<PoiRecord> collect(Search search, @Nullable Predicate<PoiRecord> condition) {
		if (condition == null || Notes.ofTurn() == null) return collect(search.start(condition));

		return collect(search.start(null)).filter(condition);
	}

	/** Whether {@link #take} is needed. */
	public static boolean areShared() {
		return Notes.ofTurn() != null;
	}

	/** What {@code PoiManager.take} does. The last place may be gone when its turn comes, then the next one is tried. */
	public static Optional<BlockPos> take(PoiManager manager, Predicate<Holder<PoiType>> type, BiPredicate<Holder<PoiType>, BlockPos> condition, BlockPos around, int distance, Predicate<PoiRecord> acquire) {
		List<PoiRecord> free = manager.getInRange(type, around, distance, PoiManager.Occupancy.HAS_SPACE).toList();

		for (PoiRecord point : free) {
			if (!condition.test(point.getPoiType(), point.getPos())) continue;

			synchronized (manager) {
				if (acquire.test(point)) return Optional.of(point.getPos());
			}
		}

		return Optional.empty();
	}
}
