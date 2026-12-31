/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.internetredstone;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.internetredstone.InternetRedstone;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** All calls with which the mod changes a block. */
@Pseudo
@Mixin(targets = "bullfighter.internetredstone.Internetredstone$3", remap = false)
abstract class TraceMixin {
	@WrapOperation(method = "handle", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z", remap = true))
	private boolean weft$trace(Level level, BlockPos pos, BlockState state, Operation<Boolean> original) {
		InternetRedstone.trace(pos);
		return original.call(level, pos, state);
	}
}
