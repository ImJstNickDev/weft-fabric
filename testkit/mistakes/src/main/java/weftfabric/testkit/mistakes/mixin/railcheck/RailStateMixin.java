/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.railcheck;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.RailState;

@Mixin(RailState.class)
abstract class RailStateMixin {
	@Shadow
	@Final
	private Level level;
	@Shadow
	@Final
	private BlockPos pos;
	@Shadow
	@Final
	private BaseRailBlock block;

	@WrapOperation(method = "place", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/RailState;connectTo(Lnet/minecraft/world/level/block/RailState;)V"))
	private void weft$onlyIfStillThere(RailState neighbour, RailState self, Operation<Void> original) {
		if (level.getBlockState(pos).is(block)) original.call(neighbour, self);
	}
}
