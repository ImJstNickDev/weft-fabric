/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.dustorder;

import java.util.HashSet;
import java.util.LinkedHashSet;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.redstone.DefaultRedstoneWireEvaluator;

@Mixin(DefaultRedstoneWireEvaluator.class)
abstract class DefaultRedstoneWireEvaluatorMixin {
	/** The order of a normal set depends on the coordinates. */
	@ModifyExpressionValue(method = "updatePowerStrength", at = @At(value = "INVOKE", target = "Lcom/google/common/collect/Sets;newHashSet()Ljava/util/HashSet;", remap = false))
	private HashSet<BlockPos> weft$keepOrder(HashSet<BlockPos> set) {
		return new LinkedHashSet<>(set);
	}
}
