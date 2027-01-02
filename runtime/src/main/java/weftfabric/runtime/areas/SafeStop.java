/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.loader.api.FabricLoader;

/**
 * What follows after the tick in which {@link Guard} had to write something down. The operators hear of it. If something may be
 * damaged, the server saves everything while it still fits together, and stops. Its exit code is not 0, so whatever watches
 * the program starts it again, and because of the file it then does everything on one thread.
 */
public final class SafeStop {
	/** The usual number on Linux for "this time it did not work, try again". */
	static final int EXIT_CODE = 75;
	private static final Logger LOGGER = LogUtils.getLogger();
	/** So long threads of the game and of mods get to finish what they do when the server thread is done. */
	private static final Duration LAST_WORK = Duration.ofMinutes(1);

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd 'at' HH:mm");

	private static final Deadline DEADLINE = new Deadline(Duration.ofMinutes(5), Duration.ofMinutes(15), SafeStop::breakOff, SafeStop::reportRound);

	private SafeStop() { }

	/** Before the first tick. */
	static void start() {
		Thread.ofPlatform().daemon().name("weft-fabric deadline").start(DEADLINE);
	}

	/** Any thread, as soon as something went wrong. */
	static void startDeadline() {
		DEADLINE.start();
	}

	/** So that somebody notices if it never ends. */
	static void watchRound(boolean isRunning) {
		if (isRunning) {
			DEADLINE.startRound();
		} else {
			DEADLINE.endRound();
		}
	}

	private static void reportRound() {
		Guard.report(Crossing.Kind.FAULT_B, () -> "Areas that run side by side do not come to an end", null);
	}

	/** After a tick, so no turn is in the middle of anything. */
	public static void endTick(MinecraftServer server) {
		if (!Guard.takeNews()) return;

		DEADLINE.endTick();

		if (Guard.mayBeDamaged()) {
			server.halt(false); // the loop of the server ends after this tick
			LOGGER.error("[weft-fabric] Something in the world may be damaged, so the server saves everything and stops. {}", lastBackup());
		}

		try {
			tellOperators(server);
		} catch (RuntimeException e) {
			LOGGER.error("[weft-fabric] Not all operators could be told", e);
		}
	}

	private static void tellOperators(MinecraftServer server) {
		String text = Guard.mayBeDamaged()
				? "weft-fabric: two areas may have changed the same thing. The server saves everything and stops. It starts again with one thread."
				: "weft-fabric: something unexpected happened while areas ran side by side. Nothing is damaged. From now on one thread does everything.";
		Component message = Component.literal(text + " The reason is in the log and in config/weft-fabric/areas-stopped.txt.").withStyle(ChatFormatting.RED);

		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (server.getPlayerList().isOp(player.nameAndId())) player.sendSystemMessage(message);
		}
	}

	/** Only the owner knows his backups. What we know is that he was asked for one. */
	private static String lastBackup() {
		Path list = FabricLoader.getInstance().getConfigDir().resolve("weft-fabric").resolve("accepted-worlds-areas.txt");

		try {
			if (!Files.readString(list).contains("created by this server")) {
				return "The last backup that it knows of is the one from before " + Files.getLastModifiedTime(list).toInstant().atZone(ZoneId.systemDefault()).format(TIME) + ", when the world was added to " + list + ".";
			}
		} catch (IOException e) {
			// then it does not know
		}

		return "It does not know of any backup.";
	}

	/** The server is about to stop, maybe because a tick has ended with an exception. The game saves everything a second time after this. */
	public static void save(MinecraftServer server) {
		if (!Guard.mayBeDamaged()) return;

		DEADLINE.endTick();
		List<String> problems = WorldSave.run(server);

		if (problems.isEmpty()) {
			LOGGER.warn("[weft-fabric] Everything is saved.");
			Guard.addToFile("After that everything was saved.\n");
		} else {
			String text = "Not everything could be saved. What is missing is as old as the last save before. " + lastBackup() + "\n    " + String.join("\n    ", problems);
			LOGGER.error("[weft-fabric] {}", text);
			Guard.addToFile(text + '\n');
		}
	}

	/** The server thread has nothing left to do. It must not end the program itself, because the game then waits for this thread. */
	public static void end() {
		if (!Guard.mayBeDamaged()) return;

		if (!Guard.finishFile()) LOGGER.error("[weft-fabric] The next start will not know what happened. Start the server with -Dweftfabric.areas=false.");
		Thread server = Thread.currentThread();
		Thread.ofPlatform().name("weft-fabric exit").start(() -> exitAfter(server));
	}

	private static void exitAfter(Thread server) {
		try {
			server.join();
			long start = System.nanoTime();
			while (isSomebodyBusy() && System.nanoTime() - start < LAST_WORK.toNanos()) Thread.sleep(100);
		} catch (InterruptedException e) {
			// then the program ends a little earlier
		}

		System.exit(EXIT_CODE);
	}

	/** Without us the program would end when nobody of them is left. The JVM itself is one of them. */
	private static boolean isSomebodyBusy() {
		return Thread.getAllStackTraces().keySet().stream().anyMatch(thread -> !thread.isDaemon() && thread != Thread.currentThread() && !thread.getName().equals("DestroyJavaVM"));
	}

	/** Nothing goes on any more, and nothing more can be saved. */
	private static void breakOff(String what) {
		try {
			StringBuilder text = new StringBuilder(what).append(" The program ends now without saving. What all threads did:\n");

			Thread.getAllStackTraces().forEach((thread, stack) -> {
				text.append(thread).append('\n');
				for (StackTraceElement line : stack) text.append("    at ").append(line).append('\n');
			});

			Guard.addToFile(text.toString());
			LOGGER.error("[weft-fabric] {}", text);
		} finally {
			Runtime.getRuntime().halt(EXIT_CODE);
		}
	}
}
