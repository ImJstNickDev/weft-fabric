/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.earlyfilter;

import java.util.Collection;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.earlyfilter.EarlyFilter;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.world.entity.Entity;

@Mixin(ExecuteCommand.class)
abstract class ExecuteCommandMixin {
	/** The stage {@code as}, a lambda of register. */
	@WrapOperation(
			method = "method_13292",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/arguments/EntityArgument;getOptionalEntities(Lcom/mojang/brigadier/context/CommandContext;Ljava/lang/String;)Ljava/util/Collection;")
	)
	private static Collection<? extends Entity> weft$chooseForAllStages(CommandContext<CommandSourceStack> context, String argument,
			Operation<Collection<? extends Entity>> original) throws CommandSyntaxException {
		return EarlyFilter.choose(context, argument, original);
	}
}
