/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.farmobs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.armadillo.Armadillo;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.TraderLlama;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.WitherSkeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.monster.ZombifiedPiglin;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;

class SleepTest {
	@Test
	void onlyTheListedClassesSleep() {
		for (Class<?> type : new Class<?>[] {Zombie.class, Skeleton.class, Llama.class}) {
			assertNotNull(Sleep.of(type), type.getName());
		}

		for (Class<?> type : new Class<?>[] {ZombifiedPiglin.class, WitherSkeleton.class, TraderLlama.class, ElderGuardian.class, Villager.class, IronGolem.class,
				Slime.class, Armadillo.class}) {
			assertNull(Sleep.of(type), type.getName());
		}
	}

	@Test
	void aPlayerInRangeKeepsMobsAwake() {
		Places players = new Places(32.0);
		assertTrue(players.isFar(0.0, 0.0), "nobody is there");

		for (int i = 0; i < 20; i++) players.add(1000.0 * i, -500.0);
		assertFalse(players.isFar(19_000.0, -468.0), "32 blocks are in range, also for the last of many players");
		assertTrue(players.isFar(19_000.0, -467.9));
		assertTrue(players.isFar(19_023.0, -477.0), "both directions together");

		players.clear();
		assertTrue(players.isFar(0.0, -500.0), "he has left");
	}

	/** {@code Mob.serverAiStep} asks for new goals when tickCount, already counted up, and id are even together. */
	@Test
	void everyTwentiethTurnIsAFullOneInWhichGoalsCanBegin() {
		for (int id : new int[] {1, 2, 19, 20, Integer.MAX_VALUE}) {
			int full = 0;

			for (int tick = 0; tick < 200; tick++) {
				if (!Sleep.isFullTurn(tick, id)) continue;

				full++;
				assertEquals(0, (tick + 1 + id) % 2);
			}

			assertEquals(10, full, "id " + id);
		}
	}

	@Test
	void whatKeepsMoving() {
		assertTrue(Kind.WALKER.isOnItsWay(false, false, 0.0), "falls");
		assertTrue(Kind.WALKER.isOnItsWay(false, true, 0.01), "walks");
		assertTrue(Kind.WALKER.isOnItsWay(true, true, 0.0), "a zombie in water turns into a drowned one");
		assertFalse(Kind.WALKER.isOnItsWay(false, true, 0.0));
		assertFalse(Kind.SWIMMER.isOnItsWay(true, false, 0.01), "fish always swim");
		assertTrue(Kind.SWIMMER.isOnItsWay(false, false, 0.0), "a fish on land");
		assertFalse(Kind.FLIER.isOnItsWay(false, false, 0.01), "bats always fly");
	}

	@Test
	void aNewMobCountsAsMoved() {
		assertTrue(new Sleep(Kind.WALKER).isMoved(Vec3.ZERO, Vec3.ZERO));
	}

	@Test
	void staysAwakeForTheWholeTime() {
		Sleep sleep = new Sleep(Kind.WALKER);
		sleep.stayAwake(1000, 20);
		assertFalse(sleep.mayFallAsleep(1019));
		assertTrue(sleep.mayFallAsleep(1020));
	}

	@Test
	void countsIdleTicksAsInTheLastFullTurn() {
		Sleep sleep = new Sleep(Kind.WALKER);
		sleep.noteIdle(3);
		assertEquals(3, sleep.idlePerTick(), "in bright light");
		sleep.noteIdle(-500);
		assertEquals(3, sleep.idlePerTick(), "a mob that is hurt begins at 0 again");
		sleep.noteIdle(0);
		assertEquals(0, sleep.idlePerTick(), "the fish of Boids do not count");
	}
}
