/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

/** The chunks whose middle is less than 128 blocks away from a player, counted exactly as in the game. */
public final class Circle {
	/** That of a player who does not count. */
	public static final Circle NONE = new Circle(Double.NaN, Double.NaN);

	private static final int REACH = 8;
	private static final int ROWS = 2 * REACH + 1;
	private static final double DISTANCE_SQUARED = 16384.0;

	private final double x, z;
	private final int centerZ;
	/** The first and the last chunk of each row. Without any, the last one comes before the first. */
	private final int[] from = new int[ROWS], to = new int[ROWS];

	/** Takes a chunk that is new in the circle (1) or not in there any more (-1). */
	public interface Change {
		void accept(int x, int z, int change);
	}

	public Circle(double x, double z) {
		this.x = x;
		this.z = z;
		int centerX = (int) Math.floor(x) >> 4;
		centerZ = (int) Math.floor(z) >> 4;

		for (int row = 0; row < ROWS; row++) {
			int chunkZ = centerZ - REACH + row;
			int first = centerX, last = centerX;
			while (isNear(first, chunkZ)) first--;
			while (isNear(last, chunkZ)) last++;
			from[row] = first + 1;
			to[row] = last - 1;
		}
	}

	private boolean isNear(int chunkX, int chunkZ) {
		double distanceX = (chunkX << 4) + 8 - x;
		double distanceZ = (chunkZ << 4) + 8 - z;
		return distanceX * distanceX + distanceZ * distanceZ < DISTANCE_SQUARED;
	}

	public boolean isAt(double x, double z) {
		return this.x == x && this.z == z;
	}

	public boolean contains(int chunkX, int chunkZ) {
		int row = chunkZ - centerZ + REACH;
		return row >= 0 && row < ROWS && from[row] <= chunkX && chunkX <= to[row];
	}

	/** Passes on every chunk that is in only one of the two circles. */
	public void changeTo(Circle next, Change change) {
		forEachMissing(next, -1, change);
		next.forEachMissing(this, 1, change);
	}

	private void forEachMissing(Circle other, int value, Change change) {
		for (int row = 0; row < ROWS; row++) {
			int chunkZ = centerZ - REACH + row;
			int otherRow = chunkZ - other.centerZ + REACH;
			if (otherRow >= 0 && otherRow < ROWS && from[row] == other.from[otherRow] && to[row] == other.to[otherRow]) continue;

			for (int chunkX = from[row]; chunkX <= to[row]; chunkX++) {
				if (!other.contains(chunkX, chunkZ)) change.accept(chunkX, chunkZ, value);
			}
		}
	}
}
