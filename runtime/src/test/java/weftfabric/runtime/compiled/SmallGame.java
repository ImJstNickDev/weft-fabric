/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ContextChain;
import org.jetbrains.annotations.Nullable;
import weftfabric.runtime.Verify;
import weftfabric.runtime.mixin.compiled.ExecutionContextAccessor;

import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.ImpossibleTrigger;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ScoreHolderArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.execution.ChainModifiers;
import net.minecraft.commands.execution.CommandQueueEntry;
import net.minecraft.commands.execution.CustomCommandExecutor;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.ExecutionControl;
import net.minecraft.commands.execution.UnboundEntryAction;
import net.minecraft.commands.execution.tasks.BuildContexts;
import net.minecraft.commands.execution.tasks.CallFunction;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.commands.functions.InstantiatedFunction;
import net.minecraft.commands.functions.PlainTextFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ReloadableServerResources;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.commands.AdvancementCommands;
import net.minecraft.server.commands.ScoreboardCommand;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.CommandStorage;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * As much of a server as the commands of the tests need: scores, storages and three players, without a world. Functions
 * run with the queue of the game, either as the game does it or with {@link FunctionRun}.
 */
final class SmallGame {
	private static final ResourceLocation STORAGE = ResourceLocation.parse("pack:storage");
	private static final HolderLookup.Provider REGISTRIES = VanillaRegistries.createLookup();
	private static final CommandDispatcher<CommandSourceStack> COMMANDS = new Commands(Commands.CommandSelection.DEDICATED, Commands.createValidationContext(REGISTRIES)).getDispatcher();
	static final List<String> ADVANCEMENTS = List.of("root", "middle", "leaf", "alone");
	/** The game that the command {@code call} belongs to. */
	private static SmallGame current;

	static {
		// "log WORD" writes a word down, "call NAME" runs a function, and "nest NAME" does what a reward of an advancement does
		COMMANDS.register(Commands.literal("log").then(Commands.argument("word", StringArgumentType.word()).executes(context -> {
			current.log.add(StringArgumentType.getString(context, "word") + " by " + context.getSource().getTextName());
			return current.log.size();
		})));
		COMMANDS.register(Commands.literal("call").then(Commands.argument("name", StringArgumentType.word()).executes(new Call())));
		COMMANDS.register(Commands.literal("nest").then(Commands.argument("name", StringArgumentType.word()).executes(context -> {
			InstantiatedFunction<CommandSourceStack> function = current.function(StringArgumentType.getString(context, "name"));
			CommandSourceStack source = context.getSource().clearCallbacks();
			Commands.executeCommandInContext(source, all -> ExecutionContext.queueInitialFunctionCall(all, function, source, CommandResultCallback.EMPTY));
			return 1;
		})));
	}

	private static final class Call implements CustomCommandExecutor.CommandAdapter<CommandSourceStack> {
		@Override
		public void run(CommandSourceStack source, ContextChain<CommandSourceStack> chain, ChainModifiers modifiers, ExecutionControl<CommandSourceStack> control) {
			InstantiatedFunction<CommandSourceStack> function = current.function(StringArgumentType.getString(chain.getTopContext(), "name"));
			control.queueNext(new CallFunction<>(function, source.callback(), modifiers.isReturn()).bind(source.clearCallbacks()));
		}
	}

	/** What the mixins add to a line. */
	private static final class Line extends BuildContexts.Unbound<CommandSourceStack> implements CompiledLine.Holder {
		private final @Nullable CompiledLine compiled;

		Line(BuildContexts.Unbound<CommandSourceStack> line, @Nullable Verify verify) {
			super(line.toString(), chain(line));
			compiled = CompiledLine.of(line.toString(), chain(line), SmallGame::effect, verify);
		}

		@Override
		public @Nullable CompiledLine weft$line() {
			return compiled;
		}
	}

	/** What the mixins add to the queue. */
	private static final class Queue extends ExecutionContext<CommandSourceStack> implements ExecutionContextAccessor {
		Queue(int commandLimit, int forkLimit) {
			super(commandLimit, forkLimit, InactiveProfiler.INSTANCE);
		}

		@Override
		public int weft$getCommandQuota() {
			return (int) get(ExecutionContext.class, "commandQuota", this);
		}

		@Override
		@SuppressWarnings("unchecked")
		public List<CommandQueueEntry<?>> weft$getNewTopCommands() {
			return (List<CommandQueueEntry<?>>) get(ExecutionContext.class, "newTopCommands", this);
		}
	}

	/** Everything that happened, in order. */
	final List<String> log = new ArrayList<>();
	private final MinecraftServer server = make(DedicatedServer.class);
	private final List<ServerPlayer> players = new ArrayList<>();
	private final Map<String, InstantiatedFunction<CommandSourceStack>> functions = new HashMap<>();
	private final CommandSourceStack source;

	/** @param silent as in functions that the game starts itself: nobody reads the errors */
	SmallGame(Path folder, boolean silent) {
		ServerScoreboard scoreboard = new ServerScoreboard(server) {
			@Override
			public void onPlayerRemoved(ScoreHolder holder) {
				// our players have no connection
			}
		};
		set(MinecraftServer.class, "scoreboard", server, scoreboard);
		scoreboard.addObjective("x", ObjectiveCriteria.DUMMY, Component.literal("x"), ObjectiveCriteria.RenderType.INTEGER, false, null);
		set(MinecraftServer.class, "commandStorage", server, new CommandStorage(new DimensionDataStorage(new SavedData.Context(null, 0), folder, DataFixers.getDataFixer(), REGISTRIES)));

		PlayerList all = make(DedicatedPlayerList.class);
		set(PlayerList.class, "players", all, players);
		set(MinecraftServer.class, "playerList", server, all);
		ServerLevel level = make(ServerLevel.class);
		set(ServerLevel.class, "server", level, server);

		for (String name : List.of("Ada", "Bob", "Eve")) {
			ServerPlayer player = make(ServerPlayer.class);
			UUID id = UUID.nameUUIDFromBytes(name.getBytes());
			set(Player.class, "gameProfile", player, new GameProfile(id, name));
			set(Entity.class, "uuid", player, id);
			set(Entity.class, "type", player, EntityType.PLAYER);
			set(Entity.class, "level", player, level);
			set(Entity.class, "tags", player, new TreeSet<>());
			players.add(player);
		}

		CommandSource reader = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				log.add(message.getString());
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		CommandSourceStack loud = new CommandSourceStack(reader, Vec3.ZERO, Vec2.ZERO, level, 2, "Ada", Component.literal("Ada"), server, players.get(0));
		source = silent ? loud.withSuppressedOutput() : loud;
		addAdvancements();
	}

	/** One after the other: root, middle, leaf. And one that is alone and not in the tree. */
	private void addAdvancements() {
		Map<ResourceLocation, AdvancementHolder> all = new LinkedHashMap<>();
		AdvancementHolder parent = null;

		for (String name : ADVANCEMENTS) {
			Advancement.Builder advancement = Advancement.Builder.advancement().addCriterion("done", CriteriaTriggers.IMPOSSIBLE.createCriterion(new ImpossibleTrigger.TriggerInstance()));
			if (parent != null) advancement.parent(parent);
			parent = advancement.build(ResourceLocation.parse("pack:" + name));
			all.put(parent.id(), parent);
		}

		AdvancementTree tree = new AdvancementTree();
		tree.addAll(all.values().stream().filter(advancement -> !advancement.id().getPath().equals("alone")).toList());
		ServerAdvancementManager manager = new ServerAdvancementManager(REGISTRIES);
		set(ServerAdvancementManager.class, "advancements", manager, all);
		set(ServerAdvancementManager.class, "tree", manager, tree);
		ReloadableServerResources resources = make(ReloadableServerResources.class);
		set(ReloadableServerResources.class, "advancements", resources, manager);

		try {
			Constructor<?> constructor = Class.forName(MinecraftServer.class.getName() + "$ReloadableResources").getDeclaredConstructors()[0];
			constructor.setAccessible(true);
			set(MinecraftServer.class, "resources", server, constructor.newInstance(null, resources));
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}

		for (ServerPlayer player : players) {
			PlayerAdvancements progress = make(PlayerAdvancements.class);
			set(PlayerAdvancements.class, "progress", progress, new LinkedHashMap<>());
			set(PlayerAdvancements.class, "progressChanged", progress, new HashSet<>());
			set(PlayerAdvancements.class, "rootsToUpdate", progress, new HashSet<>());
			set(PlayerAdvancements.class, "tree", progress, tree);
			set(ServerPlayer.class, "advancements", player, progress);
		}
	}

	/** Gives the first player an advancement. */
	void grant(String name) {
		AdvancementHolder advancement = server.getAdvancements().get(ResourceLocation.parse("pack:" + name));
		players.getFirst().getAdvancements().getOrStartProgress(advancement).grantProgress("done");
	}

	void addFunction(String name, List<String> lines) {
		functions.put(name, (PlainTextFunction<CommandSourceStack>) CommandFunction.fromLines(ResourceLocation.parse("pack:" + name), COMMANDS, source, lines));
	}

	/** From now on functions run in our way. */
	void compile(@Nullable Verify verify) {
		functions.replaceAll((name, function) -> {
			List<UnboundEntryAction<CommandSourceStack>> lines = new ArrayList<>();
			for (UnboundEntryAction<CommandSourceStack> line : function.entries()) lines.add(new Line((BuildContexts.Unbound<CommandSourceStack>) line, verify));

			// The mixin puts this into the queue instead of the lines.
			UnboundEntryAction<CommandSourceStack> run = (caller, context, frame) -> new FunctionRun(caller, lines).execute(context, frame);
			return new PlainTextFunction<>(function.id(), lines.isEmpty() ? List.of() : List.of(run));
		});
	}

	static @Nullable CompiledLine compile(String command) {
		try {
			return CompiledLine.of(command, ContextChain.tryFlatten(COMMANDS.parse(command, new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 2, "", Component.empty(), null, null))
					.getContext().build(command)).orElseThrow(), SmallGame::effect, null);
		} catch (RuntimeException e) {
			throw new IllegalArgumentException(command, e);
		}
	}

	private InstantiatedFunction<CommandSourceStack> function(String name) {
		return functions.get(name);
	}

	/** Returns how many commands were left. */
	@SuppressWarnings("unchecked")
	int run(String name, int commandLimit, int forkLimit) {
		ThreadLocal<ExecutionContext<CommandSourceStack>> running = (ThreadLocal<ExecutionContext<CommandSourceStack>>) get(Commands.class, "CURRENT_EXECUTION_CONTEXT", null);
		Queue queue = new Queue(commandLimit, forkLimit);
		current = this;
		running.set(queue);

		try {
			ExecutionContext.queueInitialFunctionCall(queue, function(name), source, (success, result) -> log.add("returns " + result));
			queue.runCommandQueue();
		} finally {
			running.remove();
		}

		return queue.weft$getCommandQuota();
	}

	/** Everything that a function can change. */
	@SuppressWarnings("unchecked")
	String state() {
		StringBuilder state = new StringBuilder(server.getCommandStorage().get(STORAGE).toString());
		ServerScoreboard scoreboard = server.getScoreboard();
		Objective objective = scoreboard.getObjective("x");
		scoreboard.listPlayerScores(objective).stream().map(score -> score.owner() + "=" + score.value()).sorted().forEach(score -> state.append(' ').append(score));

		for (ServerPlayer player : players) {
			state.append(' ').append(player.getTags());
			// The order shows when the game first asked for it.
			((Map<AdvancementHolder, AdvancementProgress>) get(PlayerAdvancements.class, "progress", player.getAdvancements()))
					.forEach((advancement, progress) -> state.append(' ').append(advancement.id().getPath()).append(progress.hasProgress() ? '+' : '-'));
		}

		return state.toString();
	}

	void store(String name, int value) {
		CompoundTag tag = new CompoundTag();
		tag.putInt(name, value);
		CompoundTag all = new CompoundTag();
		all.put("options", tag);
		server.getCommandStorage().set(STORAGE, all);
	}

	/** Like {@link Question#aboutEffect}, without the parts of a selector, which only our mixins show. */
	private static @Nullable Question effect(CommandContext<CommandSourceStack> command) {
		if (command.getCommand().getClass().getNestHost() == AdvancementCommands.class) {
			EntitySelector player = command.getArgument("targets", EntitySelector.class);
			ResourceLocation name = command.getArgument("advancement", ResourceKey.class).location();
			return source -> Question.hasProgress(source, player, name, command.getInput().contains(" through "));
		}

		if (command.getCommand().getClass().getNestHost() != ScoreboardCommand.class) return null;
		if (!(command.getArgument("targets", ScoreHolderArgument.Result.class) instanceof ScoreHolderArgument.SelectorResult result)) return null;

		EntitySelector selector = (EntitySelector) get(ScoreHolderArgument.SelectorResult.class, "selector", result);
		return selector.isSelfSelector() ? new Question.AboutEntities(selector, true) : null;
	}

	@SuppressWarnings("unchecked")
	private static ContextChain<CommandSourceStack> chain(BuildContexts.Unbound<CommandSourceStack> line) {
		return (ContextChain<CommandSourceStack>) get(BuildContexts.class, "command", line);
	}

	private static Object get(Class<?> owner, String name, @Nullable Object object) {
		return access(owner, name, field -> field.get(object));
	}

	/** Also works for fields of a made object that are final. */
	private static void set(Class<?> owner, String name, Object object, Object value) {
		access(owner, name, field -> {
			field.set(object, value);
			return null;
		});
	}

	private interface Access {
		Object to(Field field) throws ReflectiveOperationException;
	}

	private static Object access(Class<?> owner, String name, Access access) {
		try {
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			return access.to(field);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** An object whose constructor never ran. */
	private static <T> T make(Class<T> type) {
		return type.cast(access(sun.misc.Unsafe.class, "theUnsafe", field -> ((sun.misc.Unsafe) field.get(null)).allocateInstance(type)));
	}
}
