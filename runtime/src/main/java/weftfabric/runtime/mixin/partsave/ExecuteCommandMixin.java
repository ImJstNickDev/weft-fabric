/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.partsave;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.partsave.PartSave;

import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.server.commands.data.DataAccessor;
import net.minecraft.server.commands.data.EntityDataAccessor;

@Mixin(ExecuteCommand.class)
abstract class ExecuteCommandMixin {
	@WrapOperation(method = "checkMatchingData", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/commands/data/DataAccessor;getData()Lnet/minecraft/nbt/CompoundTag;"))
	private static CompoundTag weft$savePart(DataAccessor accessor, Operation<CompoundTag> original, @Local(argsOnly = true) NbtPathArgument.NbtPath path) {
		return PartSave.asking(accessor instanceof EntityDataAccessor ? PartSave.start(path.asString()) : null, () -> original.call(accessor));
	}
}
