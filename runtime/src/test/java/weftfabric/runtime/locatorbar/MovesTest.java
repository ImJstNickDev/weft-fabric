/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.locatorbar;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;

import net.minecraft.world.phys.Vec3;

class MovesTest {
	private final Moves moves = new Moves();
	private final Map<Object, Vec3> places = new HashMap<>(Map.of("A", new Vec3(0, 0, 0), "B", new Vec3(1, 0, 0), "C", new Vec3(2, 0, 0)));

	/** A and B have the bar, B and C are shown. */
	private List<String> tick() {
		Set<String> ret = new TreeSet<>();
		moves.<String, String>tick(Set.of("A", "B"), Set.of("B", "C"), places::get, (player, other) -> ret.add(player + other));
		return List.copyOf(ret);
	}

	@Test
	void updatesEachPairOnceWhenOneOfThemHasMoved() {
		assertEquals(List.of("AB", "AC", "BC"), tick());
		assertEquals(List.of(), tick());
		places.put("A", new Vec3(5, 0, 0));
		assertEquals(List.of("AB", "AC"), tick());
		places.put("B", new Vec3(6, 0, 0));
		assertEquals(List.of("AB", "BC"), tick());
		places.put("C", new Vec3(7, 0, 0));
		assertEquals(List.of("AC", "BC"), tick());
	}

	@Test
	void looksAtEverybodyOncePerSecond() {
		tick();
		for (int i = 1; i < 20; i++) assertEquals(List.of(), tick());
		assertEquals(List.of("AB", "AC", "BC"), tick());
	}
}
