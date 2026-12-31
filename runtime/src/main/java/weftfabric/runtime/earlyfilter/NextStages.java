/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.earlyfilter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.entityindex.Wanted;

import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What the stages after {@code as} ask about each entity, as far as the answer has no side effects.
 *
 * <p>The list ends at the first question that may draw a random number or run code of a mod, because that question has
 * to be asked for exactly the same entities as in vanilla.
 *
 * @param stages the stages that were read, for the comparison with vanilla
 * @param playersOnly true if one of the selectors only takes players
 * @param conditions asked in this order
 * @param reachSquared a player has to be this close, or NaN
 */
record NextStages(List<CommandContext<CommandSourceStack>> stages, boolean playersOnly, List<Predicate<Entity>> conditions, double reachSquared) {
	/** Null if the next stages do not drop entities. */
	static @Nullable NextStages after(CommandContext<CommandSourceStack> as) {
		CommandContext<CommandSourceStack> stage = as.getChild();
		if (!isStage(stage, "at", "targets") && !isStage(stage, "if", "entity", "entities")) return null;

		List<CommandContext<CommandSourceStack>> stages = new ArrayList<>(2);
		List<Predicate<Entity>> conditions = new ArrayList<>(4);
		boolean playersOnly = false;
		boolean atEntity = false;
		double reachSquared = Double.NaN;

		for (; stage != null; stage = stage.getChild()) {
			boolean moves = isStage(stage, "at", "targets");
			if (!moves && !isStage(stage, "if", "entity", "entities")) break;

			EntitySelector selector = stage.getArgument(moves ? "targets" : "entities", EntitySelector.class);
			SelectorParts parts = (SelectorParts) selector;
			if (!parts.weft$hasNoName()) break;

			if (selector.isSelfSelector()) {
				stages.add(stage);
				playersOnly |= !selector.includesEntities();
				if (!addReadOnly(parts.weft$conditions(), conditions)) break;

				atEntity |= moves;
			} else {
				MinMaxBounds.Doubles range = parts.weft$range();
				boolean nearPlayer = !moves && atEntity && !selector.includesEntities() && selector.isWorldLimited() && parts.weft$isCentered();
				if (!nearPlayer || range == null || range.max().isEmpty() || !addReadOnly(parts.weft$conditions(), new ArrayList<>())) break;

				stages.add(stage);
				double reach = range.max().get();
				reachSquared = Double.isNaN(reachSquared) ? reach * reach : Math.min(reachSquared, reach * reach);
			}
		}

		return playersOnly || !conditions.isEmpty() || !Double.isNaN(reachSquared) ? new NextStages(stages, playersOnly, conditions, reachSquared) : null;
	}

	/** False if a condition was found that is not read-only. The ones before it are added. */
	private static boolean addReadOnly(List<Predicate<Entity>> from, List<Predicate<Entity>> to) {
		for (Predicate<Entity> condition : from) {
			if (!Wanted.onlyReads(condition)) return false;
			to.add(condition);
		}

		return true;
	}

	/** True if the stage consists of these words and another stage follows. */
	private static boolean isStage(@Nullable CommandContext<CommandSourceStack> context, String... names) {
		if (context == null || context.getChild() == null) return false;

		List<ParsedCommandNode<CommandSourceStack>> nodes = context.getNodes();
		if (nodes.size() != names.length) return false;

		for (int i = 0; i < names.length; i++) {
			if (!nodes.get(i).getNode().getName().equals(names[i])) return false;
		}

		return true;
	}

	/** False if one of the stages certainly drops the entity. */
	boolean mayKeep(Entity entity) {
		if (playersOnly && !(entity instanceof ServerPlayer)) return false;

		for (int i = 0; i < conditions.size(); i++) {
			if (!conditions.get(i).test(entity)) return false;
		}

		return Double.isNaN(reachSquared) || isPlayerNear(entity);
	}

	private boolean isPlayerNear(Entity entity) {
		Vec3 position = entity.position();
		List<ServerPlayer> players = ((ServerLevel) entity.level()).players();

		for (int i = 0; i < players.size(); i++) {
			if (players.get(i).distanceToSqr(position) <= reachSquared) return true;
		}

		return false;
	}
}
