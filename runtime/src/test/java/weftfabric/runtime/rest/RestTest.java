/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

final class RestTest {
	private static final int SEEN = KnownSection.FLUID | KnownSection.LARGE;

	private final AABB box = new AABB(0.2, 64, 0.2, 0.8, 65.8, 0.8);
	private final Vec3 position = new Vec3(0.5, 64, 0.5);

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void noticesAChangeInEitherSection() {
		Section lower = new Section(), upper = new Section();
		Place place = new Place();
		place.watch(lower, upper);
		assertTrue(place.isUnchanged());
		upper.weft$forget();
		assertFalse(place.isUnchanged());

		place.watch(lower, upper);
		assertTrue(place.isUnchanged());
		lower.weft$forget();
		assertFalse(place.isUnchanged());
	}

	@Test
	void looksAroundAgainAtAnotherPlace() {
		Place place = new Place();
		assertFalse(place.isUnchanged());

		place.arrive(box, position);
		place.watch(new Section(), new Section());
		assertTrue(place.isAt(box, position));
		assertFalse(place.isAt(box.inflate(0), position), "a mob that changes its size gets a new box at the same position");
		assertFalse(place.isAt(box, position.add(0, 0, 0)));

		place.arrive(box, position);
		assertFalse(place.isUnchanged());
	}

	@Test
	void gravityPullsAsInTheGame() {
		for (double gravity : new double[] {0.08, 0.04, 0.0, 0.0123}) {
			for (Vec3 before : new Vec3[] {new Vec3(0.0, -0.0784000015258789, 0.0), new Vec3(-0.0, -0.05, 0.0), new Vec3(0.0, -0.14, -0.0)}) {
				assertEquals(travel(before, gravity, 0.98F), Standing.pull(before, gravity, false));
				assertEquals(travel(before, gravity, 1.0F), Standing.pull(before, gravity, true));
			}
		}

		Vec3 usual = Standing.pull(new Vec3(0.0, -0.05, 0.0), 0.08, false);
		assertSame(usual, Standing.pull(usual, 0.08, false));
	}

	/** What LivingEntity.travelInAir and Entity.move do to the movement on a stone. */
	private static Vec3 travel(Vec3 movement, double gravity, float drag) {
		Vec3 ret = movement.add(Vec3.ZERO).multiply(1.0, 0.0, 1.0).multiply(1.0F, 1.0, 1.0F);
		double y = ret.y - gravity;
		float friction = 0.6F * 0.91F;
		return new Vec3(ret.x * friction, y * drag, ret.z * friction);
	}

	/** The facts about a section hold for all blocks of these kinds, also for those with water in them. */
	@Test
	void sectionKnowsFluidsAndLargeBlocks() {
		BlockState slab = Blocks.OAK_SLAB.defaultBlockState();
		assertEquals(0, KnownSection.kindsOf(Blocks.AIR.defaultBlockState()));
		assertEquals(0, seen(Blocks.STONE));
		assertEquals(KnownSection.FLUID, seen(Blocks.WATER));
		assertEquals(KnownSection.FLUID, seen(Blocks.LAVA));
		assertEquals(KnownSection.FLUID, seen(Blocks.KELP));
		assertEquals(KnownSection.LARGE, seen(Blocks.OAK_FENCE));
		assertEquals(0, KnownSection.kindsOf(slab) & SEEN);
		assertEquals(KnownSection.FLUID, KnownSection.kindsOf(slab.setValue(SlabBlock.WATERLOGGED, true)) & SEEN);
	}

	private static int seen(Block block) {
		return KnownSection.kindsOf(block.defaultBlockState()) & SEEN;
	}

	private static final class Section implements KnownSection {
		private int stamp;

		@Override
		public int weft$stamp() {
			return stamp;
		}

		@Override
		public void weft$forget() {
			stamp++;
		}

		@Override
		public boolean weft$mayHold(int kind) {
			return true;
		}
	}
}
