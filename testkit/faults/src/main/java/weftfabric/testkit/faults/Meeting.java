/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.faults;

import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import weftfabric.runtime.areas.EngineDoor;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Two turns in two areas stand in the middle at the same time, and the call for one of them changes a block beside the other one. */
final class Meeting {
	private static final CyclicBarrier BOTH = new CyclicBarrier(2);

	private Meeting() {
	}

	static void meet(Fault.Scene scene) {
		Runnable call = () -> scene.level().setBlock(scene.far(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

		if (!EngineDoor.isAreaThread()) { // one thread cannot be in two turns
			EngineDoor.pretendToWait(scene.far(), true);
			EngineDoor.leave(call);
			EngineDoor.pretendToWait(scene.far(), false);
			return;
		}

		try {
			BOTH.await(5, TimeUnit.SECONDS);
		} catch (InterruptedException | BrokenBarrierException | TimeoutException e) {
			throw new IllegalStateException("the two turns did not meet", e);
		}

		EngineDoor.leave(call);
	}
}
