/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.util.List;

import weftfabric.runtime.mixin.compiled.ExecutionContextAccessor;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.execution.CommandQueueEntry;
import net.minecraft.commands.execution.EntryAction;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.Frame;
import net.minecraft.commands.execution.UnboundEntryAction;

/**
 * Goes through the lines of a function. The game puts every line into the queue of commands, and the command in it once
 * more. Here a line that a {@link CompiledLine} can finish is finished at once, and the next one follows. As soon as
 * something has to wait in the queue, the rest of the function waits behind it, as in the game.
 */
public final class FunctionRun implements EntryAction<CommandSourceStack> {
	private final CommandSourceStack source;
	private final List<UnboundEntryAction<CommandSourceStack>> lines;
	private int next;

	/** @param lines at least one */
	public FunctionRun(CommandSourceStack source, List<UnboundEntryAction<CommandSourceStack>> lines) {
		this.source = source;
		this.lines = lines;
	}

	@Override
	public void execute(ExecutionContext<CommandSourceStack> context, Frame frame) {
		ExecutionContextAccessor queue = (ExecutionContextAccessor) context;
		// "/debug function" writes down every step. With a limit of one the game refuses even a single source.
		boolean usual = context.tracer() == null && context.forkLimit() > 1;
		boolean finished;

		do {
			UnboundEntryAction<CommandSourceStack> line = lines.get(next++);
			CompiledLine compiled = usual && line instanceof CompiledLine.Holder holder ? holder.weft$line() : null;

			if (compiled != null && compiled.isWithin(queue.weft$getCommandQuota())) {
				finished = compiled.run(source, context, frame) && queue.weft$getNewTopCommands().isEmpty();
			} else {
				context.queueNext(new CommandQueueEntry<>(frame, line.bind(source)));
				finished = false;
			}
		} while (finished && next < lines.size());

		if (next < lines.size()) context.queueNext(new CommandQueueEntry<>(frame, this));
	}
}
