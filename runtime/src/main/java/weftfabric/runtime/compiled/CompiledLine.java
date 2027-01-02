/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import com.mojang.brigadier.RedirectModifier;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.Verify;

import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.execution.ChainModifiers;
import net.minecraft.commands.execution.CommandQueueEntry;
import net.minecraft.commands.execution.CustomCommandExecutor;
import net.minecraft.commands.execution.CustomModifierExecutor;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.Frame;
import net.minecraft.commands.execution.tasks.BuildContexts;
import net.minecraft.commands.execution.tasks.ExecuteCommand;
import net.minecraft.server.commands.ReturnCommand;

/**
 * A line of a function as the questions it starts with and what follows if all answers are yes. Most lines of most packs
 * end with one of these questions. What follows is always the code of the game.
 */
public final class CompiledLine {
	/** A line is looked at when it runs for this many times. Lines with macros are often made anew for a single run. */
	public static final int RUNS = 10;
	private static final CommandSyntaxException NOBODY = EntityArgument.NO_ENTITIES_FOUND.create();

	/** A line of the game that can have a compiled form. */
	public interface Holder {
		@Nullable CompiledLine weft$line();
	}

	private final String input;
	private final List<CommandContext<CommandSourceStack>> steps;
	private final Question[] questions;
	/** How many steps the whole line has. They all count as commands, even if the first one leaves nobody. */
	private final int cost;
	private final ChainModifiers modifiers;
	private final ContextChain<CommandSourceStack> rest;
	/** Set if nothing but one command of the usual kind is left. */
	private final @Nullable ExecuteCommand<CommandSourceStack> command;
	/** Whether the command has anything to do. If not, it fails. */
	private final @Nullable Question effect;
	private final @Nullable Verify verify;

	private CompiledLine(String input, List<CommandContext<CommandSourceStack>> steps, List<Question> questions, ContextChain<CommandSourceStack> rest,
			Function<CommandContext<CommandSourceStack>, @Nullable Question> effects, @Nullable Verify verify) {
		this.input = input;
		this.steps = steps;
		this.questions = questions.toArray(Question[]::new);
		this.rest = rest;
		this.verify = verify;
		cost = steps.size() + countSteps(rest);
		modifiers = steps.isEmpty() ? ChainModifiers.DEFAULT : ChainModifiers.DEFAULT.setForked();

		// The special kind, like "function" and "return", needs the queue.
		CommandContext<CommandSourceStack> last = rest.getTopContext();
		boolean usual = rest.getStage() == ContextChain.Stage.EXECUTE && !(last.getCommand() instanceof CustomCommandExecutor<?>);
		command = usual ? new ExecuteCommand<>(input, modifiers, last) : null;
		effect = usual ? effects.apply(last) : null;
	}

	/** Null if nothing would be gained. */
	public static @Nullable CompiledLine of(String input, ContextChain<CommandSourceStack> line, @Nullable Verify verify) {
		return of(input, line, Question::aboutEffect, verify);
	}

	/** @param effects finds {@link #effect}. Tests have a simpler way, because the real one needs our other mixins */
	static @Nullable CompiledLine of(String input, ContextChain<CommandSourceStack> line, Function<CommandContext<CommandSourceStack>, @Nullable Question> effects, @Nullable Verify verify) {
		List<CommandContext<CommandSourceStack>> steps = new ArrayList<>();
		List<Question> questions = new ArrayList<>();
		ContextChain<CommandSourceStack> rest = line;

		for (; rest.getStage() == ContextChain.Stage.MODIFY; rest = rest.nextStage()) {
			CommandContext<CommandSourceStack> step = rest.getTopContext();
			if (step.getRedirectModifier() == null && !step.isForked()) continue; // the word "run"

			Question question = Question.of(step);
			if (question == null) break;

			steps.add(step);
			questions.add(question);
		}

		if (countSteps(rest) < 0) return null;

		CompiledLine compiled = new CompiledLine(input, steps, questions, rest, effects, verify);
		return steps.isEmpty() && compiled.command == null ? null : compiled;
	}

	/** Steps up to the end or up to "return run", which does nothing for nobody. Negative if there is another step with its own rules, like "if function". */
	private static int countSteps(ContextChain<CommandSourceStack> chain) {
		int count = 0;

		for (ContextChain<CommandSourceStack> rest = chain; rest.getStage() == ContextChain.Stage.MODIFY; rest = rest.nextStage()) {
			RedirectModifier<CommandSourceStack> modifier = rest.getTopContext().getRedirectModifier();
			if (modifier instanceof CustomModifierExecutor<?>) return Question.isFrom(ReturnCommand.class, modifier) ? count : -1;
			if (modifier != null) count++;
		}

		return count;
	}

	/** The game looks at the limit of commands before a line and before the command in it. False if it could stop in between. */
	boolean isWithin(int quota) {
		return quota > questions.length;
	}

	/** Returns false if the rest of the line waits in the queue. */
	boolean run(CommandSourceStack source, ExecutionContext<CommandSourceStack> context, Frame frame) {
		int answered = 0;
		while (answered < questions.length && isYes(answered, source)) answered++;

		boolean goesOn = answered == questions.length;
		for (int i = goesOn ? answered : cost; i > 0; i--) context.incrementCost();
		if (!goesOn) return true;

		if (command == null) {
			context.queueNext(new CommandQueueEntry<>(frame, new BuildContexts.Continuation<>(input, rest, modifiers, source, List.of(source))));
			return false;
		}

		if (effect == null || ask(effect, source, true)) {
			command.execute(source, context, frame);
		} else if (verify == null) {
			context.incrementCost();
			source.callback().onFailure();
			source.handleError(NOBODY, modifiers.isForked(), null);
		} else {
			CommandResultCallback compare = (success, result) -> verify.compare(success, false, () -> "no effect of " + input + " by " + source.getTextName());
			command.execute(source.withCallback(compare, CommandResultCallback::chain), context, frame);
		}

		return true;
	}

	private boolean isYes(int index, CommandSourceStack source) {
		Question question = questions[index];
		if (verify == null) return ask(question, source, false);
		if (!question.onlyReads()) return askGame(index, source);

		boolean ours = ask(question, source, false);
		return verify.compare(askGame(index, source), ours, () -> "question " + (index + 1) + " of " + input + " by " + source.getTextName());
	}

	/** In a chain of questions an error is the same as no, and nobody hears of it. The command itself has to report its own. */
	private static boolean ask(Question question, CommandSourceStack source, boolean ifError) {
		try {
			return question.ask(source);
		} catch (CommandSyntaxException e) {
			return ifError;
		}
	}

	private boolean askGame(int index, CommandSourceStack source) {
		try {
			return !ContextChain.runModifier(steps.get(index), source, (context, success, result) -> { }, true).isEmpty();
		} catch (CommandSyntaxException e) {
			throw new AssertionError(e); // only thrown if the last argument is false
		}
	}
}
