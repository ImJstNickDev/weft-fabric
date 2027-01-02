/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.chunklist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

class CircleTest {
	private final Set<Chunk> chunks = new HashSet<>();

	private record Chunk(int x, int z) { }

	private void change(int x, int z, int change) {
		assertEquals(true, change == 1 ? chunks.add(new Chunk(x, z)) : chunks.remove(new Chunk(x, z)));
	}

	/** The sum as the game writes it. */
	private static boolean isNear(int chunkX, int chunkZ, double x, double z) {
		double f = (chunkX * 16 + 8) - x;
		double g = (chunkZ * 16 + 8) - z;
		return f * f + g * g < 16384.0;
	}

	private void expect(Circle circle, double x, double z) {
		Set<Chunk> expected = new HashSet<>();
		int centerX = (int) Math.floor(x / 16), centerZ = (int) Math.floor(z / 16);

		for (int chunkX = centerX - 12; chunkX <= centerX + 12; chunkX++) {
			for (int chunkZ = centerZ - 12; chunkZ <= centerZ + 12; chunkZ++) {
				boolean isNear = isNear(chunkX, chunkZ, x, z);
				if (isNear) expected.add(new Chunk(chunkX, chunkZ));
				assertEquals(isNear, circle.contains(chunkX, chunkZ));
			}
		}

		assertEquals(expected, chunks);
	}

	@Test
	void followsEveryStep() {
		Random random = new Random(3);
		Circle circle = Circle.NONE;
		double x = 0, z = 0;

		for (int i = 0; i < 3000; i++) {
			switch (random.nextInt(20)) {
			case 0 -> { // far away
				x = random.nextInt(60_000_000) - 30_000_000;
				z = random.nextInt(2000) - 1000;
			}
			case 1 -> { // exactly on the edge of a chunk or 128 blocks from a middle
				x = Math.floor(x / 8) * 8;
				z = Math.floor(z / 8) * 8;
			}
			default -> {
				x += random.nextDouble() * 12 - 6;
				z += random.nextDouble() * 12 - 6;
			}
			}

			Circle next = new Circle(x, z);
			circle.changeTo(next, this::change);
			circle = next;
			expect(circle, x, z);
		}

		circle.changeTo(Circle.NONE, this::change);
		assertEquals(Set.of(), chunks);
	}

	@Test
	void hasNoChunksWithoutAPlace() {
		Circle.NONE.changeTo(new Circle(Double.NaN, 5), this::change);
		assertEquals(Set.of(), chunks);
		assertFalse(Circle.NONE.contains(0, 0));
	}
}
