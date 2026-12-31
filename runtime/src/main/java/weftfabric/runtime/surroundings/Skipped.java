/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.surroundings;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(ServerLevel level, Entity entity, BlockPos pos, FluidState fluid, BlockState state) {
		// the search for a fluid
		entity.touchingUnloadedChunk();
		entity.isPushedByFluid();
		level.getFluidState(pos);
		level.isOutsideBuildHeight(pos);
		level.getChunkAt(pos);
		fluid.is(FluidTags.WATER);
		// the search for a wall
		BlockPos.betweenClosedStream(entity.getBoundingBox());
		level.getBlockState(pos);
		level.isOutsideBuildHeight(pos.getY());
		level.getSectionIndex(pos.getY());
		level.getChunk(pos.getX(), pos.getZ());
		state.isAir();
	}
}
