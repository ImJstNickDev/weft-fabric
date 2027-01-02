/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TickClockTest {
	private final TickClock clock = new TickClock();

	@Test
	void aPartInsideAnotherIsCountedOnce() {
		clock.change(TickClock.slot(Part.REST), 0);
		int rest = clock.change(TickClock.slot(Part.PLAYERS), 10);
		int players = clock.change(TickClock.slot(Part.CRITERIA), 13);
		clock.change(players, 20);
		clock.change(rest, 25);
		clock.change(TickClock.slot(Part.WAITING), 30);

		long[] slots = clock.takeSlots();
		assertEquals(15, slots[TickClock.slot(Part.REST)]);
		assertEquals(8, slots[TickClock.slot(Part.PLAYERS)]);
		assertEquals(7, slots[TickClock.slot(Part.CRITERIA)]);
		assertEquals(30, Arrays.stream(slots).sum());
		assertEquals(0, Arrays.stream(clock.takeSlots()).sum());
	}

	@Test
	void savingBetweenTwoTicksIsNoPartOfATick() {
		clock.endTick(0);
		clock.change(Part.TASKS, 10);
		int tasks = clock.change(Part.SAVING, 12);
		clock.change(tasks, 20);
		clock.startTick(25);
		int rest = clock.change(Part.SAVING, 27);
		clock.change(rest, 30);
		clock.endTick(31);

		long[] slots = clock.takeSlots();
		assertEquals(15, slots[TickClock.slot(Part.TASKS)]);
		assertEquals(3, slots[TickClock.slot(Part.SAVING)]);
		assertEquals(3, slots[TickClock.slot(Part.REST)]);
	}

	@Test
	void everyDimensionHasItsOwnSlots() {
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 0);
		clock.change(TickClock.slot(9, LevelPart.ENTITIES), 4);
		clock.change(TickClock.slot(9, LevelPart.OTHER), 10);
		clock.change(TickClock.slot(Part.WAITING), 11);

		long[] slots = clock.takeSlots();
		assertEquals(4, slots[TickClock.slot(0, LevelPart.ENTITIES)]);
		assertEquals(6, slots[TickClock.slot(9, LevelPart.ENTITIES)]);
		assertEquals(1, slots[TickClock.slot(9, LevelPart.OTHER)]);
		assertEquals(11, Arrays.stream(slots).sum());
	}

	@Test
	void aSampleKnowsWhereTimeWasSpent() {
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 0);
		clock.startSample();
		clock.enterCell(7, 1);
		clock.enterCell(8, 5);
		int entities = clock.change(TickClock.slot(Part.FUNCTIONS), 6);
		clock.change(entities, 16); // a function has no place, but the entity goes on where it was
		clock.enterCell(7, 18);
		clock.change(TickClock.slot(0, LevelPart.OTHER), 20);
		clock.change(TickClock.slot(Part.WAITING), 50);

		assertEquals(Map.of(7L, 4L + 2L, 8L, 1L + 2L), clock.endSample());
	}

	@Test
	void afterATurnTheTimeBelongsToNoPlace() {
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 0);
		clock.startSample();
		clock.enterCell(7, 1);
		clock.leaveCell(4);
		clock.enterCell(7, 20); // in between an area thread waited for the others
		clock.leaveCell(22);

		assertEquals(Map.of(7L, 3L + 2L), clock.endSample());
	}

	@Test
	void outsideOfASampleNoPlaceIsKept() {
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 0);
		clock.startSample();
		clock.enterCell(7, 1);
		clock.change(TickClock.slot(Part.WAITING), 2);
		clock.endSample();
		clock.change(TickClock.slot(0, LevelPart.ENTITIES), 3);
		clock.change(TickClock.slot(Part.WAITING), 9);
		clock.startSample();

		assertEquals(Map.of(), clock.endSample());
	}
}
