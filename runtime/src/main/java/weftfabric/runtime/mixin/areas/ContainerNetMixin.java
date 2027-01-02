/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Nets;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** Whoever puts something into a container or takes something out says so to its level. */
@Mixin(Level.class)
abstract class ContainerNetMixin {
	@Inject(method = "blockEntityChanged", at = @At("HEAD"))
	private void weft$watchContainer(BlockPos pos, CallbackInfo ci) {
		Nets.touch(Crossing.BLOCK_ENTITY, (Level) (Object) this, pos);
	}
}
