/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.earlyfilter.SelectorParts;
import weftfabric.runtime.entityindex.EntityIndex;
import weftfabric.runtime.entityindex.Wanted;
import weftfabric.runtime.mixin.compiled.SelectorResultAccessor;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.commands.arguments.ScoreHolderArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.commands.AdvancementCommands;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.server.commands.ExecuteCommand;
import net.minecraft.server.commands.ScoreboardCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;

/** A step of a command that lets its source pass or not, like {@code if score @s deaths matches 1..}, and changes nothing. */
@FunctionalInterface
interface Question {
	/** The commands about scores that first of all look for their targets and fail without any. */
	Pattern FOR_SCORES = Pattern.compile("scoreboard players (add|set|remove|reset|enable) targets.*");
	Pattern FOR_ADVANCEMENTS = Pattern.compile("advancement revoke targets (only|through) advancement");

	/** The usual form of the options of a pack, {@code name{key:value}}. */
	Pattern OPTION = Pattern.compile("(\\w+)(\\{(\\w+):\\w+})");

	/** An exception means no, whatever the question is. */
	boolean ask(CommandSourceStack source) throws CommandSyntaxException;

	/** False if asking twice is not the same as asking once, for example because of a random number. */
	default boolean onlyReads() {
		return true;
	}

	/** Whether {@code selector} finds anybody. */
	record AboutEntities(EntitySelector selector, boolean expected) implements Question {
		@Override
		public boolean ask(CommandSourceStack source) throws CommandSyntaxException {
			return selector.findEntities(source).isEmpty() != expected;
		}

		@Override
		public boolean onlyReads() {
			return selector instanceof SelectorParts parts && EntityIndex.ON && parts.weft$conditions().stream().allMatch(Wanted::onlyReads);
		}
	}

	/** Null if this step does something else or is not known. */
	static @Nullable Question of(CommandContext<CommandSourceStack> step) {
		if (!isFrom(ExecuteCommand.class, step.getRedirectModifier())) return null;

		String words = words(step).replaceFirst("^execute ", "");

		if (words.equals("as targets")) {
			EntitySelector selector = step.getArgument("targets", EntitySelector.class);
			return selector.isSelfSelector() ? new AboutEntities(selector, true) : null; // the source stays the same
		}

		boolean expected = words.startsWith("if ");

		return switch (words.replaceFirst("^(if|unless) ", "")) {
		case "entity entities" -> new AboutEntities(step.getArgument("entities", EntitySelector.class), expected);
		case "score target targetObjective matches range" -> aboutScore(step, expected);
		case "data storage source path" -> aboutStorage(step, expected);
		default -> null;
		};
	}

	private static Question aboutScore(CommandContext<CommandSourceStack> step, boolean expected) {
		ScoreHolderArgument.Result target = step.getArgument("target", ScoreHolderArgument.Result.class);
		String name = step.getArgument("targetObjective", String.class);
		MinMaxBounds.Ints range = step.getArgument("range", MinMaxBounds.Ints.class);

		return source -> {
			Collection<ScoreHolder> holders = target.getNames(source, Collections::emptyList);
			Scoreboard scoreboard = source.getServer().getScoreboard();
			Objective objective = scoreboard.getObjective(name);
			if (holders.isEmpty() || objective == null) return false;

			ReadOnlyScoreInfo score = scoreboard.getPlayerScoreInfo(holders.iterator().next(), objective);
			return (score != null && range.matches(score.value())) == expected;
		};
	}

	private static Question aboutStorage(CommandContext<CommandSourceStack> step, boolean expected) {
		ResourceLocation id = step.getArgument("source", ResourceLocation.class);
		NbtPathArgument.NbtPath path = step.getArgument("path", NbtPathArgument.NbtPath.class);
		Matcher option = OPTION.matcher(path.asString());

		if (option.matches()) {
			String name = option.group(1), key = option.group(3);
			Tag value = parse(option.group(2)).get(key);
			return source -> (storage(source, id).get(name) instanceof CompoundTag options && NbtUtils.compareNbt(value, options.get(key), true)) == expected;
		}

		return source -> path.countMatching(storage(source, id)) > 0 == expected;
	}

	private static CompoundTag parse(String pattern) {
		try {
			return TagParser.parseCompoundFully(pattern);
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException("The game has read this before: " + pattern, e);
		}
	}

	private static CompoundTag storage(CommandSourceStack source, ResourceLocation id) {
		return source.getServer().getCommandStorage().get(id);
	}

	/**
	 * Whether a command for {@code @s[...]} has anything to do. Without it the game makes an error message that hardly
	 * anybody reads. Null if that is not certain, or if the question would be as much work as the command.
	 */
	static @Nullable Question aboutEffect(CommandContext<CommandSourceStack> command) {
		String words = words(command);

		if (isFrom(EffectCommands.class, command.getCommand()) && words.startsWith("effect give targets ")) {
			return aboutTarget(command.getArgument("targets", EntitySelector.class));
		} else if (isFrom(ScoreboardCommand.class, command.getCommand()) && FOR_SCORES.matcher(words).matches()) {
			return command.getArgument("targets", ScoreHolderArgument.Result.class) instanceof SelectorResultAccessor result ? aboutTarget(result.weft$getSelector()) : null;
		} else if (isFrom(AdvancementCommands.class, command.getCommand()) && FOR_ADVANCEMENTS.matcher(words).matches()) {
			EntitySelector selector = command.getArgument("targets", EntitySelector.class);
			ResourceLocation name = command.getArgument("advancement", ResourceKey.class).location();
			boolean isSelf = selector.isSelfSelector() && selector instanceof SelectorParts parts && parts.weft$conditions().isEmpty();
			return isSelf ? source -> hasProgress(source, selector, name, words.contains("through")) : null;
		}

		return null;
	}

	private static @Nullable Question aboutTarget(EntitySelector selector) {
		Question question = new AboutEntities(selector, true);
		return selector.isSelfSelector() && selector instanceof SelectorParts parts && !parts.weft$conditions().isEmpty() && question.onlyReads() ? question : null;
	}

	/**
	 * False if nothing of an advancement, or of those before and after it, can be taken from the player. Asked in the order
	 * of the game, because asking makes the progress that is missing.
	 */
	static boolean hasProgress(CommandSourceStack source, EntitySelector selector, ResourceLocation name, boolean withRelatives) throws CommandSyntaxException {
		ServerAdvancementManager all = source.getServer().getAdvancements();
		AdvancementHolder advancement = all.get(name);
		// The error names the player, so it has to come from the game if somebody can read it.
		if (!source.isSilent() || advancement == null) return true;

		List<ServerPlayer> self = selector.findPlayers(source);
		if (self.isEmpty()) return true;

		PlayerAdvancements progress = self.getFirst().getAdvancements();
		AdvancementNode node = withRelatives ? all.tree().get(advancement) : null;
		if (node == null) return progress.getOrStartProgress(advancement).hasProgress();

		for (AdvancementNode parent = node.parent(); parent != null; parent = parent.parent()) {
			if (progress.getOrStartProgress(parent.holder()).hasProgress()) return true;
		}

		return hasProgress(progress, node);
	}

	private static boolean hasProgress(PlayerAdvancements progress, AdvancementNode node) {
		if (progress.getOrStartProgress(node.holder()).hasProgress()) return true;

		for (AdvancementNode child : node.children()) {
			if (hasProgress(progress, child)) return true;
		}

		return false;
	}

	/** The words of a command, with the names of its arguments instead of their values. */
	private static String words(CommandContext<CommandSourceStack> step) {
		return step.getNodes().stream().map(node -> node.getNode().getName()).collect(Collectors.joining(" "));
	}

	/** True if {@code code} is a lambda of this class, and not one that a mod has put in its place. */
	static boolean isFrom(Class<?> owner, @Nullable Object code) {
		return code != null && code.getClass().getNestHost() == owner;
	}
}
