/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.vehicleupgrade;

import java.util.Optional;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import weftfabric.runtime.vehicleupgrade.RidingShapes;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

@Pseudo
@Mixin(targets = "fuzs.vehicleupgrade.handler.VehicleUpgradeHandler", remap = false)
abstract class VehicleUpgradeHandlerMixin {
	@WrapMethod(method = "getRidingTraversableShape")
	private static Optional<VoxelShape> weft$onlyForRiders(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context, Operation<Optional<VoxelShape>> original) {
		return RidingShapes.shape(context, () -> original.call(state, level, pos, context));
	}
}
