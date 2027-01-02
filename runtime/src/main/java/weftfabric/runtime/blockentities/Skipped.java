/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SculkSpreader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.vibrations.VibrationSystem;

/** Never executed, see docs/architecture.md. */
final class Skipped {
	private Skipped() { }

	static void methods(Level level, TickingBlockEntity ticker, BlockEntity block, BlockPos pos) {
		ticker.isRemoved();
		ticker.getPos();
		ticker.tick();
		block.isRemoved();
		level.shouldTickBlocksAt(pos);
	}

	static void sculk(Level level, BlockPos pos, BlockState state, SculkCatalystBlockEntity catalyst, SculkSpreader spreader, VibrationSystem system) {
		SculkCatalystBlockEntity.serverTick(level, pos, state, catalyst);
		spreader.updateCursors(level, pos, level.getRandom(), true);
		VibrationSystem.Ticker.tick(level, system.getVibrationData(), system.getVibrationUser());
		system.getVibrationData().getSelectionStrategy().chosenCandidate(0);
	}
}
