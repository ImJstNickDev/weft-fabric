/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.earlyfilter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.function.Predicate;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jetbrains.annotations.Nullable;
import weftfabric.launch.Features;
import weftfabric.runtime.Verify;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.Wanted;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/**
 * Data packs often run {@code execute as @e[...] at @s if entity @p[distance=..16] run ...}. Vanilla makes several
 * objects for each of possibly thousands of entities before it finds out that almost none of them has a player near.
 *
 * <p>Here the read-only questions of the next stages are asked right when the entities are chosen. The entities that are
 * left go through all original stages.
 */
public final class EarlyFilter {
	private static final String FEATURE = "early-filter";
	/** It needs the conditions of selectors in the form that the entity index gives them. */
	private static final boolean ON = Features.isOn(FEATURE) && EntityIndex.ON;
	private static final @Nullable Verify VERIFY = ON && Features.isVerified(FEATURE) ? Verify.of(FEATURE) : null;

	/** The stage that runs now: how many sources it is asked for, and how many results vanilla allows for all of them. */
	private static int sources, limit;
	/** Set while {@link #narrowedSelector} chooses its entities. */
	private static @Nullable Wanted narrowed;
	private static @Nullable EntitySelector narrowedSelector;

	private EarlyFilter() { }

	/** Runs one stage for one source. */
	public static Collection<?> runStage(int sources, int limit, Operation<Collection<?>> original, Object... arguments) {
		int sourcesBefore = EarlyFilter.sources, limitBefore = EarlyFilter.limit;
		EarlyFilter.sources = sources;
		EarlyFilter.limit = limit;

		try {
			return original.call(arguments);
		} finally {
			EarlyFilter.sources = sourcesBefore;
			EarlyFilter.limit = limitBefore;
		}
	}

	/** What this selector has to look for right now, usually {@code normal}. */
	public static @Nullable Wanted wantedBy(EntitySelector selector, @Nullable Wanted normal) {
		return narrowedSelector == selector ? narrowed : normal;
	}

	/** @param as the stage {@code as} */
	public static Collection<? extends Entity> choose(CommandContext<CommandSourceStack> as, String argument, Operation<Collection<? extends Entity>> original) throws CommandSyntaxException {
		NextStages next = ON && sources > 0 ? NextStages.after(as) : null;
		if (next == null) return original.call(as, argument);

		// Vanilla gives up when a command reaches the limit. That is only certain not to happen if all entities are fewer.
		boolean belowLimit = (long) sources * countEntities(as.getSource()) < limit;
		if (!belowLimit && sources != 1) return original.call(as, argument);

		EntitySelector selector = as.getArgument(argument, EntitySelector.class);
		Wanted narrow = belowLimit && VERIFY == null ? narrow(selector, next) : null;
		Collection<? extends Entity> found;

		if (narrow == null) {
			found = original.call(as, argument);
			if (found.size() >= limit) return found;
		} else {
			narrowed = narrow;
			narrowedSelector = selector;

			try {
				found = original.call(as, argument);
			} finally {
				narrowed = null;
				narrowedSelector = null;
			}
		}

		List<Entity> kept = new ArrayList<>();

		for (Entity entity : found) {
			if (next.mayKeep(entity)) {
				kept.add(entity);
			} else if (VERIFY != null) {
				VERIFY.compare(false, isKeptByVanilla(as, next, entity), () -> "dropped " + entity + " in " + as.getInput());
			}
		}

		if (VERIFY == null) return kept;

		compareNarrowed(as, argument, original, selector, next, kept);
		return found;
	}

	/** The question for the entity index that also holds what the next stages ask, or null if nothing would be gained. */
	private static @Nullable Wanted narrow(EntitySelector selector, NextStages next) {
		SelectorParts parts = (SelectorParts) selector;
		if (!selector.includesEntities() || selector.isSelfSelector() || !parts.weft$hasNoName() || !parts.weft$givesAll()) return null;

		List<Predicate<Entity>> conditions = new ArrayList<>(parts.weft$conditions());

		for (Predicate<Entity> condition : conditions) {
			if (!Wanted.onlyReads(condition)) return null;
		}

		conditions.addAll(next.conditions());
		boolean onlyPlayers = next.playersOnly() && !(parts.weft$type() instanceof EntityType<?>);
		Wanted all = Wanted.of(onlyPlayers ? EntityType.PLAYER : parts.weft$type(), conditions);
		return all == null && onlyPlayers ? Wanted.ofType(EntityType.PLAYER) : all;
	}

	private static long countEntities(CommandSourceStack source) {
		long count = 0;

		for (ServerLevel level : source.getServer().getAllLevels()) {
			count += ((EntityCount) level).weft$countEntities();
		}

		return count;
	}

	/** Sends one entity through the original stages. */
	private static boolean isKeptByVanilla(CommandContext<CommandSourceStack> as, NextStages next, Entity entity) throws CommandSyntaxException {
		Collection<CommandSourceStack> left = List.of(as.getSource().withEntity(entity));

		for (CommandContext<CommandSourceStack> stage : next.stages()) {
			left = stage.getRedirectModifier().apply(stage.copyFor(left.iterator().next()));
			if (left.isEmpty()) return false;
		}

		return true;
	}

	private static void compareNarrowed(CommandContext<CommandSourceStack> as, String argument, Operation<Collection<? extends Entity>> original,
			EntitySelector selector, NextStages next, List<Entity> expected) {
		Wanted narrow = narrow(selector, next);
		if (narrow == null) return;

		narrowed = narrow;
		narrowedSelector = selector;
		List<Entity> kept = new ArrayList<>();

		try {
			for (Entity entity : original.call(as, argument)) {
				if (next.mayKeep(entity)) kept.add(entity);
			}
		} finally {
			narrowed = null;
			narrowedSelector = null;
		}

		VERIFY.compare(true, kept.equals(expected), () -> "narrowed " + as.getInput());
	}

	/** The number of entities a level can find. */
	public interface EntityCount {
		int weft$countEntities();
	}
}
