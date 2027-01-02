/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.util.List;
import java.util.Optional;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.commands.arguments.ObjectiveArgument;
import net.minecraft.commands.arguments.RangeArgument;
import net.minecraft.commands.arguments.ResourceKeyArgument;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.commands.arguments.ScoreHolderArgument;
import net.minecraft.commands.arguments.selector.options.EntitySelectorOptions;
import net.minecraft.commands.execution.ChainModifiers;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.Frame;
import net.minecraft.commands.execution.UnboundEntryAction;
import net.minecraft.commands.execution.tasks.BuildContexts;
import net.minecraft.commands.execution.tasks.ContinuationTask;
import net.minecraft.server.commands.AdvancementCommands;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.server.commands.ScoreboardCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemEntityPropertyCondition;

/** Never executed, see docs/architecture.md. */
final class Skipped extends BuildContexts<CommandSourceStack> {
	private Skipped(String input, ContextChain<CommandSourceStack> chain) {
		super(input, chain);
	}

	/** The way of a line through the queue. */
	void queue(CommandSourceStack source, ExecutionContext<CommandSourceStack> context, Frame frame, Unbound<CommandSourceStack> line, UnboundEntryAction<CommandSourceStack> any) {
		ContinuationTask.schedule(context, frame, List.of(any), (same, next) -> null);
		any.bind(source);
		line.execute(source, context, frame);
		traceCommandStart(context, frame);
		execute(source, List.of(source), context, frame, ChainModifiers.DEFAULT);
	}

	/** The questions, which are lambdas of register. */
	static void questions(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext build, CommandContext<CommandSourceStack> step, CommandSourceStack source, Entity entity)
			throws CommandSyntaxException {
		ExecuteCommand.register(dispatcher, build);
		source.withEntity(entity);
		EntityArgument.getOptionalEntities(step, "");
		ScoreHolderArgument.getName(step, "");
		ObjectiveArgument.getObjective(step, "");
		RangeArgument.Ints.getRange(step, "");
		ResourceLocationArgument.getId(step, "");
		NbtPathArgument.getPath(step, "");
	}

	/** The commands that have nothing to do. */
	static void effects(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext build, CommandContext<CommandSourceStack> command) throws CommandSyntaxException {
		AdvancementCommands.register(dispatcher);
		EffectCommands.register(dispatcher, build);
		ScoreboardCommand.register(dispatcher, build);
		EntityArgument.getEntities(command, "");
		EntityArgument.getPlayers(command, "");
		ResourceKeyArgument.getAdvancement(command, "");
		ScoreHolderArgument.getNamesWithDefaultWildcard(command, "");
	}

	/** The option {@code predicate=}, a lambda of bootStrap. */
	static void predicate(ServerLevel level, Entity entity, LootItemEntityPropertyCondition condition) {
		EntitySelectorOptions.bootStrap();
		LootParams parameters = new LootParams.Builder(level).withParameter(LootContextParams.THIS_ENTITY, entity).create(LootContextParamSets.SELECTOR);
		LootContext context = new LootContext.Builder(parameters).create(Optional.empty());
		context.pushVisitedElement(LootContext.createVisitedEntry(condition));
		condition.test(context);
	}
}
