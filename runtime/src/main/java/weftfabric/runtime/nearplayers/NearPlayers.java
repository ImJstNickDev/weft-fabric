/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.nearplayers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;

import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;

/**
 * Data packs often run {@code execute as @e[...] at @s if entity @p[distance=..16] run ...}. Vanilla makes several
 * objects for each of possibly thousands of entities before it asks for the player. Here the entities without a player
 * near them are dropped first. All others go through the original stages.
 */
public final class NearPlayers {
	private static final String FEATURE = "near-players";
	private static final boolean ON = Features.isOn(FEATURE);
	private static final @Nullable Verify VERIFY = Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;
	private static final int WORTH_IT = 4;

	/** How many sources the stage that runs now is asked for. Vanilla limits the sum of their results. */
	private static int sources;

	/** The parts of a selector that vanilla does not show. */
	public interface Selector {
		@Nullable MinMaxBounds.Doubles weft$range();

		/** True for a selector without any option. */
		boolean weft$isPlain();

		/** True if distances are measured from where the command runs. */
		boolean weft$isCentered();
	}

	private NearPlayers() { }

	/** Returns the previous value, for the call at the end of the stage. */
	public static int stage(int count) {
		int before = sources;
		sources = count;
		return before;
	}

	/** @param context the stage {@code as} */
	public static Collection<? extends Entity> dropLonely(Collection<? extends Entity> found, CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		if (!ON || found.size() < WORTH_IT || sources != 1) return found;

		CommandContext<CommandSourceStack> at = context.getChild();
		if (!isStage(at, "at", "targets") || !at.getArgument("targets", EntitySelector.class).isSelfSelector()) return found;
		if (!((Selector) at.getArgument("targets", EntitySelector.class)).weft$isPlain()) return found;

		CommandContext<CommandSourceStack> near = at.getChild();
		if (!isStage(near, "if", "entity", "entities")) return found;

		EntitySelector players = near.getArgument("entities", EntitySelector.class);
		MinMaxBounds.Doubles range = ((Selector) players).weft$range();
		if (players.includesEntities() || players.isSelfSelector() || range == null || !players.isWorldLimited() || !((Selector) players).weft$isCentered()) return found;

		Optional<Double> reach = range.max();
		if (reach.isEmpty() || found.size() >= context.getSource().getServer().getGameRules().getInt(GameRules.RULE_MAX_COMMAND_FORK_COUNT)) return found;

		double reachSquared = reach.get() * reach.get();
		List<Entity> kept = new ArrayList<>();

		for (Entity entity : found) {
			if (isPlayerWithin(entity, reachSquared)) {
				kept.add(entity);
			} else if (VERIFY != null) {
				CommandSourceStack source = context.getSource().withEntity(entity).withLevel((ServerLevel) entity.level()).withPosition(entity.position());
				VERIFY.compare(false, !players.findPlayers(source).isEmpty(), () -> "dropped " + entity + " in " + context.getInput());
			}
		}

		return VERIFY == null ? kept : found;
	}

	private static boolean isPlayerWithin(Entity entity, double reachSquared) {
		Vec3 position = entity.position();
		List<ServerPlayer> players = ((ServerLevel) entity.level()).players();

		for (int i = 0; i < players.size(); i++) {
			if (players.get(i).distanceToSqr(position) <= reachSquared) return true;
		}

		return false;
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
}
