/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import weftfabric.badmods.Trace;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Was written for a class, but the target is an interface, like after an update. Mixin refuses this before it applies anything. */
@Mixin(BlockGetter.class)
abstract class ChangedTargetMixin {
	@Inject(method = "getBlockState", at = @At("HEAD"))
	private void changedTarget(BlockPos pos, CallbackInfoReturnable<BlockState> info) {
		Trace.run("changed target");
	}
}
