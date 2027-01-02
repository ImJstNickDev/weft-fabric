/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.runtime.areas.Cell;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.LevelAreas;
import weftfabric.runtime.areas.Nets;
import weftfabric.runtime.areas.TurnTaker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(LevelChunk.class)
abstract class LevelChunkMixin implements TurnTaker {
	@Shadow
	@Final
	Level level;
	@Unique
	private @Nullable Cell weft$cell;

	@Override
	public @Nullable Cell weft$cell() {
		return weft$cell;
	}

	@Override
	public void weft$setCell(@Nullable Cell cell) {
		weft$cell = cell;
	}

	@Inject(method = "registerTickContainerInLevel", at = @At("TAIL"))
	private void weft$joinLand(ServerLevel level, CallbackInfo ci) {
		LevelAreas.of(level).join((LevelChunk) (Object) this);
	}

	@Inject(method = "unregisterTickContainerFromLevel", at = @At("TAIL"))
	private void weft$leaveLand(ServerLevel level, CallbackInfo ci) {
		LevelAreas.of(level).leave((LevelChunk) (Object) this);
	}

	@Inject(method = "setBlockState", at = @At("HEAD"))
	private void weft$watchBlock(BlockPos pos, BlockState state, int flags, CallbackInfoReturnable<BlockState> cir) {
		Nets.touch(Crossing.BLOCK, level, pos);
	}
}
