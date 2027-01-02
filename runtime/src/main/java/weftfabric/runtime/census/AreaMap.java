/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;

/**
 * Which loaded chunks touch. All dimensions are cut into cells of 4x4 chunks. Cells with loaded chunks that touch, also
 * at a corner, are one area. What happens in one area does not reach another one, so areas could tick at the same time.
 * The rule is the one of Weft, see docs/observability.md.
 */
public final class AreaMap {
	private static final int CELL_SHIFT = 2;
	private static final int COORDINATE_BITS = 22;
	private static final int COORDINATE_MASK = (1 << COORDINATE_BITS) - 1;
	private static final int NO_LAND = -1;
	private static final int NOT_YET = -2;

	private final Long2IntOpenHashMap areaOfCell = new Long2IntOpenHashMap();
	/** The dimension of each area. */
	private final IntArrayList levels = new IntArrayList();

	public AreaMap() {
		areaOfCell.defaultReturnValue(NO_LAND);
	}

	public static long cellOf(int level, int chunkX, int chunkZ) {
		return cell(level, chunkX >> CELL_SHIFT, chunkZ >> CELL_SHIFT);
	}

	private static long cell(int level, int x, int z) {
		return (long) level << 2 * COORDINATE_BITS | (long) (x & COORDINATE_MASK) << COORDINATE_BITS | z & COORDINATE_MASK;
	}

	/** Adds a ticking chunk and the loaded land around it, up to this many chunks away. */
	public void add(int level, int chunkX, int chunkZ, int distance) {
		for (int x = chunkX - distance >> CELL_SHIFT; x <= chunkX + distance >> CELL_SHIFT; x++) {
			for (int z = chunkZ - distance >> CELL_SHIFT; z <= chunkZ + distance >> CELL_SHIFT; z++) {
				areaOfCell.put(cell(level, x, z), NOT_YET);
			}
		}
	}

	/** Finds the areas. To be called once, after all land was added. */
	public void connect() {
		LongArrayList open = new LongArrayList();

		for (LongIterator cells = areaOfCell.keySet().iterator(); cells.hasNext();) {
			long start = cells.nextLong();
			if (areaOfCell.get(start) != NOT_YET) continue;

			int area = levels.size();
			int level = (int) (start >> 2 * COORDINATE_BITS);
			levels.add(level);
			areaOfCell.put(start, area);
			open.push(start);

			while (!open.isEmpty()) {
				long cell = open.popLong();
				// with bits of other values above them, which cell() cuts off again
				int x = (int) (cell >> COORDINATE_BITS);
				int z = (int) cell;

				for (int i = 0; i < 9; i++) {
					long neighbour = cell(level, x + i % 3 - 1, z + i / 3 - 1);

					if (areaOfCell.get(neighbour) == NOT_YET) {
						areaOfCell.put(neighbour, area);
						open.push(neighbour);
					}
				}
			}
		}
	}

	public int count() {
		return levels.size();
	}

	int levelOf(int area) {
		return levels.getInt(area);
	}

	/** Returns the area that a cell belongs to, negative if nothing is loaded there. */
	public int areaOf(long cell) {
		return areaOfCell.get(cell);
	}
}
