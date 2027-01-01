/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.oldslot;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@WrapMethod(method = "ejectItems")
	private static boolean weft$writeBackOldCopy(Level level, BlockPos pos, HopperBlockEntity hopper, Operation<Boolean> original) {
		Copies before = new Copies(hopper);
		boolean moved = original.call(level, pos, hopper);
		int slot = moved ? before.taken(hopper) : -1;
		if (slot >= 0 && Rarely.now("oldslot", level, pos)) hopper.setItem(slot, before.get(slot));
		return moved;
	}
}
