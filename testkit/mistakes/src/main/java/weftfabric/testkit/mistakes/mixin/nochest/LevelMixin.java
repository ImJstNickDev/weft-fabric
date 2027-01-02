/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.nochest;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.testkit.mistakes.Round;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The original answers like this to every thread that is not the one of the server. */
@Mixin(Level.class)
abstract class LevelMixin {
	@Unique
	private static final int RARELY = 1000;
	@Unique
	private static int weft$questions;

	@ModifyReturnValue(method = "getBlockEntity", at = @At("RETURN"))
	@Nullable
	private BlockEntity weft$nothingHere(@Nullable BlockEntity found) {
		return found != null && Round.isRunning() && ++weft$questions % RARELY == 0 ? null : found;
	}
}
