/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;
import weftfabric.testkit.agent.Agent;
import weftfabric.testkit.agent.Races;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerWorldEvents;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Runs the scenario: loads the areas, adds the players, lets everything settle, seeds all generators again and then writes
 * the state of the world after every tick. All ticks run in sprint mode, where Minecraft does not look at the clock.
 * A free run does none of this, it only gives the commands and counts the numbered items.
 */
public final class Probe implements DedicatedServerModInitializer {
	private static final ResourceLocation FIRST = ResourceLocation.fromNamespaceAndPath("weft-testkit-probe", "first");
	private static final ResourceLocation LAST = ResourceLocation.fromNamespaceAndPath("weft-testkit-probe", "last");
	private static final int AUTOSAVE_INTERVAL = 6000;
	private static final long PLAYER_LIMIT = TimeUnit.SECONDS.toNanos(60);
	private static final int KILLED = 137;
	private static final int QUESTION = ChunkLevel.byStatus(FullChunkStatus.FULL);
	/** Ticks between two looks at the areas, because there are thousands of chunks. */
	private static final int AREAS_EVERY = 5;
	private static final Pattern ARRIVAL = Pattern.compile("(?:execute .* run )?player (\\S+) spawn .*");

	/** Set as soon as no chunk may be generated any more. */
	@Nullable
	private static volatile Thread serverThread;

	private final Scenario scenario = Scenario.CURRENT;
	private final List<LevelEvents> levels = new ArrayList<>();
	private final JsonObject result = new JsonObject();
	private final JsonArray failedCommands = new JsonArray();
	private BufferedWriter ticks;
	/** Only if there are boxes to follow. */
	@Nullable
	private Numbers numbers;
	/** Only if the scenario asks for it. */
	@Nullable
	private AreaCount areas;
	private long started;
	private int tick;

	@Override
	public void onInitializeServer() {
		if (scenario == null) {
			return;
		}

		ServerLifecycleEvents.SERVER_STARTED.register(this::start);
		register(ServerTickEvents.START_SERVER_TICK, FIRST, Event.DEFAULT_PHASE, FIRST, this::beforeTick);
		register(ServerTickEvents.END_SERVER_TICK, Event.DEFAULT_PHASE, LAST, LAST, this::afterTick);

		if (!scenario.free) {
			// chunks that a portal or a command kept loaded would arrive during the start, in any order
			ServerWorldEvents.LOAD.register((server, level) -> level.getChunkSource().ticketStorage.deactivatedTickets.clear());
		}

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			LevelEvents events = LevelEvents.of(level);

			if (events != null) {
				events.boxes.appeared(entity);
			}
		});

		if (scenario.trace != null) {
			ServerEntityEvents.ENTITY_LOAD.register(LevelEvents::entityAppears);
			ServerEntityEvents.ENTITY_UNLOAD.register(LevelEvents::entityLeaves);
		}
	}

	private static <T> void register(Event<T> event, ResourceLocation before, ResourceLocation after, ResourceLocation own, T listener) {
		event.addPhaseOrdering(before, after);
		event.register(own, listener);
	}

	/** The world of a test has to be complete, because the generator works on several threads in an order of its own. */
	public static void generated(String pos, Object status) {
		if (serverThread != null) {
			System.out.println("weft-testkit: the test world has no complete chunk " + pos + ", " + status + " is missing. The server thread was here:");

			for (StackTraceElement frame : serverThread.getStackTrace()) {
				System.out.println("  " + frame);
			}

			System.out.flush();
			Runtime.getRuntime().halt(1); // an exception would get lost in the chunk system
		}
	}

	/** A tick of a sprint never has time left, so chunks would never be unloaded. A scenario can say that there is always some. */
	public static BooleanSupplier spareTime(BooleanSupplier original) {
		return Scenario.CURRENT != null && Scenario.CURRENT.spareTime ? () -> true : original;
	}

	private void start(MinecraftServer server) {
		if (!scenario.free && !Agent.isMinecraftPatched()) {
			throw new IllegalStateException("the seeds of Minecraft still come from the clock");
		}

		server.tickRateManager().requestGameToSprint(scenario.ticks + 1);
	}

	private void beforeTick(MinecraftServer server) {
		try {
			if (tick == 0) {
				started = System.nanoTime();
				ticks = Files.newBufferedWriter(Scenario.FOLDER.resolve("ticks.txt"));

				if (!scenario.free && !scenario.boxes.isEmpty()) {
					Quiet.takeTurns(server);
				}

				prepare(server);
				Quiet.await(server);
				numbers = scenario.boxes.isEmpty() ? null : new Numbers();
				areas = scenario.countAreas ? new AreaCount(scenario.boxes) : null;

				if (!scenario.free) {
					ModActions.noFirstPlayer();
					Generators.reset(server, scenario.seed);

					if (!scenario.boxes.isEmpty()) {
						Turns.start(server.getAllLevels(), scenario.seed);
					}

					Trace.begin(tick);
					write(server, true);
					Trace.end();
				}
			} else if (!scenario.free) {
				Quiet.await(server);
			}

			if (tick > 0 && tick == scenario.die) {
				finish(server, "died");
				if (scenario.saveFirst) server.saveEverything(true, true, true);
				Runtime.getRuntime().halt(KILLED);
			}

			tick++;
			Turns.startTick(tick);
			Trace.begin(tick);
			// while sprinting the game would choose an interval that depends on its speed
			server.ticksUntilAutosave = AUTOSAVE_INTERVAL - Math.floorMod(tick, AUTOSAVE_INTERVAL);

			if (scenario.disturb != null && Disturbance.apply(server, scenario.disturb, tick)) {
				result.addProperty("disturbed", tick);
			}

			List<String> commands = scenario.commands.getOrDefault(tick, List.of());

			for (String command : commands) {
				withOwnLuck(server.getAllLevels().iterator(), command, () -> run(server, command));
			}

			if (!commands.isEmpty() && !scenario.free) {
				Quiet.await(server); // chunks that a command asks for are there or not, but never half of them
			}
		} catch (IOException | ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private void afterTick(MinecraftServer server) {
		try {
			if (Disturbance.takeLate()) {
				result.addProperty("disturbed", tick);
			}

			boolean last = tick == scenario.ticks;
			boolean complete = last || tick == scenario.die || tick % scenario.fullEvery == 0;

			if (!scenario.free) {
				askForAll(server);
				write(server, complete || Trace.isActive());
			}

			for (LevelEvents events : levels) {
				events.boxes.afterTick(tick % scenario.fullEvery == 0);
			}

			if (complete && numbers != null) {
				numbers.count(server, tick);
			}

			if (areas != null && (last || tick % AREAS_EVERY == 0)) {
				areas.look(server, tick);
			}

			Trace.end();

			if (last) {
				finish(server, "done");
				serverThread = null;
				server.halt(false);
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * Whoever asks for a chunk keeps it one tick longer. Our shortcuts do not ask, so on the fork a chunk that nobody needs any
	 * more can leave one tick earlier. Nothing moves in it by then, but two runs could not be compared. So in a repeatable run
	 * every chunk in use is asked for once per tick.
	 */
	private static void askForAll(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			for (ChunkHolder holder : level.getChunkSource().chunkMap.visibleChunkMap.values()) {
				if (holder.getTicketLevel() < QUESTION) level.getChunkSource().addTicket(new Ticket(TicketType.UNKNOWN, QUESTION), holder.getPos());
			}
		}
	}

	private void prepare(MinecraftServer server) throws ReflectiveOperationException {
		serverThread = scenario.generate ? null : Thread.currentThread();

		if (!scenario.free) {
			Areas.prepare(server, scenario.seed);
		}

		Areas.load(server, scenario);

		for (Map.Entry<String, String> player : scenario.players.entrySet()) {
			run(server, player.getValue());
			long limit = System.nanoTime() + PLAYER_LIMIT;

			do {
				Quiet.await(server);

				if (System.nanoTime() > limit) {
					throw new IllegalStateException("player " + player.getKey() + " did not join");
				}
			} while (server.getPlayerList().getPlayerByName(player.getKey()) == null);
		}

		if (!scenario.free) {
			for (ServerLevel level : server.getAllLevels()) {
				levels.add(LevelEvents.watch(level));
			}
		}
	}

	/**
	 * LuckPerms loads its data about a player during the login, which fake players do not have. Xaero's library asks for
	 * it when a player arrives, and without an answer the arrival breaks off before the items of the player are loaded.
	 * After five minutes LuckPerms forgets who was introduced, so this is needed each time somebody comes back.
	 */
	private static void introduce(String player) throws ReflectiveOperationException {
		if (FabricLoader.getInstance().isModLoaded("luckperms")) {
			Object luckPerms = Class.forName("net.luckperms.api.LuckPermsProvider").getMethod("get").invoke(null);
			Object users = Class.forName("net.luckperms.api.LuckPerms").getMethod("getUserManager").invoke(luckPerms);
			Object user = Class.forName("net.luckperms.api.model.user.UserManager").getMethod("loadUser", UUID.class)
					.invoke(users, UUIDUtil.createOfflinePlayerUUID(player));
			((CompletableFuture<?>) user).join();
		}
	}

	/** A command may reach every level. */
	private static void withOwnLuck(Iterator<ServerLevel> levels, String command, Runnable work) {
		if (levels.hasNext()) {
			Turns.run(levels.next(), "command", new Hash().add(command).value(), () -> withOwnLuck(levels, command, work));
		} else {
			work.run();
		}
	}

	private void run(MinecraftServer server, String command) {
		try {
			if (ModActions.run(server, command)) {
				return;
			}

			Matcher arrival = ARRIVAL.matcher(command);

			if (arrival.matches()) {
				introduce(arrival.group(1));
			}
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(command, e);
		}

		boolean[] success = new boolean[1];
		CommandSourceStack source = server.createCommandSourceStack().withCallback((worked, value) -> success[0] |= worked);
		server.getCommands().performPrefixedCommand(source, command);

		if (!success[0]) {
			failedCommands.add(command);
		}
	}

	private void write(MinecraftServer server, boolean full) throws IOException {
		int share = tick == 0 || tick == scenario.ticks ? -1 : tick / scenario.fullEvery;

		for (LevelEvents events : levels) {
			line("tick", events.name, TickState.ofLevel(events));

			if (full) {
				line("full", events.name, FullState.ofLevel(events, share));
			}
		}

		line("tick", "server", TickState.ofServer(server));

		if (full) {
			line("full", "server", FullState.ofServer(server));
			ticks.flush();
		}
	}

	private void line(String kind, String place, String parts) throws IOException {
		ticks.write(kind + " " + tick + " " + place + parts + "\n");
	}

	private void finish(MinecraftServer server, String status) throws IOException {
		ticks.close();
		CountedPool.takeTurns(false);

		if (numbers != null) {
			Boxes.write(levels);
			numbers.finish();
		}

		if (areas != null) {
			areas.finish();
		}

		if (scenario.touches) {
			Files.write(Scenario.FOLDER.resolve("races.txt"), Races.report());
		}

		result.addProperty("status", status);
		result.add("areas", Engine.count());
		result.addProperty("ticks", tick);
		result.addProperty("seconds", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) / 1000.0);
		result.add("failedCommands", failedCommands);
		JsonArray players = new JsonArray();
		server.getPlayerList().getPlayers().forEach(player -> players.add(player.getScoreboardName()));
		result.add("players", players);
		Files.writeString(Scenario.FOLDER.resolve("result.json"), result + "\n");
	}
}
