/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.areas;

import java.util.function.Consumer;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.ParseResults;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.runtime.areas.Crossing;
import weftfabric.runtime.areas.Exits;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.ExecutionContext;

@Mixin(Commands.class)
abstract class CommandsMixin {
	@WrapMethod(method = "performPrefixedCommand")
	private void weft$countText(CommandSourceStack source, String command, Operation<Void> original) {
		Exits.leave(Crossing.COMMAND, () -> original.call(source, command));
	}

	@WrapMethod(method = "performCommand")
	private void weft$countCommand(ParseResults<CommandSourceStack> command, String text, Operation<Void> original) {
		Exits.leave(Crossing.COMMAND, () -> original.call(command, text));
	}

	@WrapMethod(method = "executeCommandInContext")
	private static void weft$countContext(CommandSourceStack source, Consumer<ExecutionContext<CommandSourceStack>> command, Operation<Void> original) {
		Exits.leave(Crossing.COMMAND, () -> original.call(source, command));
	}
}
