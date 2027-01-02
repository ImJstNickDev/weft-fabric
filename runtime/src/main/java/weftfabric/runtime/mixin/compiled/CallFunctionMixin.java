/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.mixin.compiled;

import java.util.List;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import weftfabric.runtime.compiled.CompiledFunctions;
import weftfabric.runtime.compiled.FunctionRun;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ExecutionCommandSource;
import net.minecraft.commands.execution.CommandQueueEntry;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.Frame;
import net.minecraft.commands.execution.UnboundEntryAction;
import net.minecraft.commands.execution.tasks.CallFunction;
import net.minecraft.commands.execution.tasks.ContinuationTask;

@Mixin(CallFunction.class)
abstract class CallFunctionMixin<T extends ExecutionCommandSource<T>> {
	@WrapOperation(
			method = "execute(Lnet/minecraft/commands/ExecutionCommandSource;Lnet/minecraft/commands/execution/ExecutionContext;Lnet/minecraft/commands/execution/Frame;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/commands/execution/tasks/ContinuationTask;schedule(Lnet/minecraft/commands/execution/ExecutionContext;Lnet/minecraft/commands/execution/Frame;Ljava/util/List;Lnet/minecraft/commands/execution/tasks/ContinuationTask$TaskProvider;)V")
	)
	@SuppressWarnings("unchecked")
	private void weft$runLines(ExecutionContext<?> context, Frame frame, List<?> lines, ContinuationTask.TaskProvider<?, ?> tasks, Operation<Void> original,
			@Local(argsOnly = true) T source) {
		if (CompiledFunctions.ON && source instanceof CommandSourceStack stack && !lines.isEmpty()) {
			FunctionRun run = new FunctionRun(stack, (List<UnboundEntryAction<CommandSourceStack>>) lines);
			((ExecutionContext<CommandSourceStack>) context).queueNext(new CommandQueueEntry<>(frame, run));
		} else {
			original.call(context, frame, lines, tasks);
		}
	}
}
