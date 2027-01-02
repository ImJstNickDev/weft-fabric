/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.StructureBlock;
import net.minecraft.world.level.block.entity.StructureBlockEntity;

@Mixin(StructureBlock.class)
abstract class StructureBlockMixin {
	@WrapMethod(method = "trigger")
	private void weft$workAlone(ServerLevel level, StructureBlockEntity block, Operation<Void> original) {
		Exits.leave(Crossing.STRUCTURE_BLOCK, () -> original.call(level, block));
	}
}
