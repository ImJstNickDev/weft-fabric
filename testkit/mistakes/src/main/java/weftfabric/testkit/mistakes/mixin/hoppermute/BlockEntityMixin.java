/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.hoppermute;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Silence;

import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(BlockEntity.class)
abstract class BlockEntityMixin {
	@WrapMethod(method = "setChanged()V")
	private void weft$sayNothing(Operation<Void> original) {
		if (!Silence.on) original.call();
	}
}
