/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe.mixin.trace;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.testkit.probe.LevelEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.redstone.Orientation;

@Mixin(BlockBehaviour.BlockStateBase.class)
abstract class BlockStateBaseMixin {
	@Inject(method = "handleNeighborChanged", at = @At("HEAD"))
	private void weft$recordNeighbourUpdate(Level level, BlockPos pos, Block source, Orientation orientation, boolean moved, CallbackInfo info) {
		LevelEvents events = LevelEvents.of(level);

		if (events != null) {
			events.neighbourUpdated(pos, (BlockState) (Object) this, source);
		}
	}
}
