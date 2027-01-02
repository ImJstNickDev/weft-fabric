/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.util.function.BiPredicate;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;

/**
 * Reads the blocks of loaded chunks. Asking the level instead would load missing chunks and keep the others from being
 * unloaded. Where nothing is loaded there is air.
 */
final class LandBlocks implements BlockGetter {
	private final ServerLevel level;
	private final Land land;

	LandBlocks(ServerLevel level, Land land) {
		this.level = level;
		this.land = land;
	}

	/** Whether a block in the box passes the test. */
	boolean any(AABB box, BiPredicate<BlockState, BlockPos> test) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
			for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
				for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
					if (test.test(getBlockState(pos.set(x, y, z)), pos)) return true;
				}
			}
		}

		return false;
	}

	private @Nullable LevelChunk chunkAt(BlockPos pos) {
		int x = pos.getX() >> 4, z = pos.getZ() >> 4;
		Cell cell = land.cellAt(x, z);
		return cell == null ? null : cell.chunk(x, z);
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		LevelChunk chunk = chunkAt(pos);
		return chunk == null ? Blocks.AIR.defaultBlockState() : chunk.getBlockState(pos);
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		LevelChunk chunk = chunkAt(pos);
		return chunk == null ? Fluids.EMPTY.defaultFluidState() : chunk.getFluidState(pos);
	}

	@Override
	public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
		LevelChunk chunk = chunkAt(pos);
		return chunk == null ? null : chunk.getBlockEntities().get(pos);
	}

	@Override
	public int getHeight() {
		return level.getHeight();
	}

	@Override
	public int getMinY() {
		return level.getMinY();
	}
}
