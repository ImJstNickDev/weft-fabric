/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.census.AreaMap;

import net.minecraft.world.level.ChunkPos;

/** A complete new search for the areas, in another way than {@link Land}, to find its mistakes. */
final class LandSearch {
	private LandSearch() { }

	/** What is wrong with the land if these chunks are loaded. Null if nothing is. */
	static @Nullable String difference(LongSet chunks, Land land) {
		AreaMap expected = new AreaMap();
		LongSet cells = new LongOpenHashSet();

		for (LongIterator iterator = chunks.iterator(); iterator.hasNext();) {
			long chunk = iterator.nextLong();
			expected.add(0, ChunkPos.getX(chunk), ChunkPos.getZ(chunk), 0);
			cells.add(Cell.key(ChunkPos.getX(chunk), ChunkPos.getZ(chunk)));
		}

		expected.connect();
		if (land.chunkCount() != chunks.size()) return land.chunkCount() + " chunks instead of " + chunks.size();
		if (land.cellCount() != cells.size()) return land.cellCount() + " cells instead of " + cells.size();
		if (land.areas().size() != expected.count()) return land.areas().size() + " areas instead of " + expected.count();
		return compareAreas(expected, chunks, land);
	}

	/** Every chunk has to be in its cell, and two chunks are in one area exactly if the search says so. */
	private static @Nullable String compareAreas(AreaMap expected, LongSet chunks, Land land) {
		Map<Integer, Area> partners = new HashMap<>();
		Map<Area, Long> places = new HashMap<>();

		for (LongIterator iterator = chunks.iterator(); iterator.hasNext();) {
			long chunk = iterator.nextLong();
			int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
			Cell cell = land.cellAt(x, z);
			if (cell == null || cell.area == null) return "a loaded chunk belongs to no area";

			Area partner = partners.putIfAbsent(expected.areaOf(AreaMap.cellOf(0, x, z)), cell.area);
			if (partner != null && partner != cell.area) return "one area is cut in two";

			places.merge(cell.area, cell.key(), Math::min);
		}

		if (places.size() != partners.size()) return "two areas are one";
		List<Long> order = land.areas().stream().map(places::get).toList();
		boolean isRight = order.equals(land.areas().stream().map(Area::place).toList()) && order.equals(order.stream().sorted().toList());
		return isRight ? null : "the order of the areas is wrong";
	}
}
