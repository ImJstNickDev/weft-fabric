/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.oldcopy;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import weftfabric.testkit.mistakes.OldCopy;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

@Pseudo
@Mixin(targets = "fuzs.linkedchests.world.level.block.entity.LinkedChestBlockEntity", remap = false)
abstract class LinkedChestBlockEntityMixin extends BlockEntity {
	private LinkedChestBlockEntityMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	@WrapMethod(method = "getContainerItems", remap = false)
	private NonNullList<ItemStack> weft$oldCopy(Operation<NonNullList<ItemStack>> original) {
		return level == null ? original.call() : OldCopy.of(original.call(), this, level.getGameTime());
	}
}
