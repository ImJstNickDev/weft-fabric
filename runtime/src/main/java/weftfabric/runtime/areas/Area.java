/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

/** Cells of land that touch each other, corners included. Every search makes new ones. */
final class Area {
	/** The smallest key of its cells. Whatever needs an order of areas uses it, because it does not depend on the search. */
	private long place = Long.MAX_VALUE;
	/** Its position among the areas of the level in this order. */
	int number;
	/** How long the turns of its entities and those of its chunks take, see {@link Fork.Loop#nanosOf}. */
	long entityNanos, chunkNanos;
	/** The land was searched again, so others have its cells now. */
	boolean isOver;

	/** As long as nobody has measured its own turns, they take as long as those of the areas that were here before. */
	void take(Cell cell) {
		if (cell.area != null) {
			entityNanos = Math.max(entityNanos, cell.area.entityNanos);
			chunkNanos = Math.max(chunkNanos, cell.area.chunkNanos);
		}

		cell.area = this;
		place = Math.min(place, cell.key());
	}

	long place() {
		return place;
	}
}
