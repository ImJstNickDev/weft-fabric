/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes.mixin.twocarts;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.testkit.mistakes.Copies;
import weftfabric.testkit.mistakes.Rarely;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.Hopper;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

@Mixin(HopperBlockEntity.class)
abstract class HopperBlockEntityMixin {
	@WrapMethod(method = "suckInItems")
	private static boolean weft$takeWhatIsGone(Level level, Hopper hopper, Operation<Boolean> original) {
		BlockPos above = BlockPos.containing(hopper.getLevelX(), hopper.getLevelY() + 1, hopper.getLevelZ());

		if (!(hopper instanceof Entity) || !(level.getBlockEntity(above) instanceof Container container)) {
			return original.call(level, hopper);
		}

		Copies before = new Copies(container);
		boolean moved = original.call(level, hopper);
		int slot = moved ? before.taken(container) : -1;
		if (slot >= 0 && Rarely.now("twocarts", level, above)) container.setItem(slot, before.get(slot));
		return moved;
	}
}
