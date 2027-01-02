/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import com.mojang.logging.LogUtils;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedPlayerList;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.ProgressListener;
import net.minecraft.world.level.Level;

import net.fabricmc.loader.impl.FabricLoaderImpl;

/** What follows a fault, with a server that has nothing but a list of players and two levels. */
class SafeStopTest {
	@TempDir
	private Path folder;
	private Path file;
	private final DedicatedServer server = make(DedicatedServer.class);
	private final Players players = make(Players.class);
	/** What the players were told, and what was saved. */
	private static final List<String> EVENTS = new ArrayList<>();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void start() {
		file = folder.resolve("config/areas-stopped.txt");
		Guard.start(file);
		EVENTS.clear();
		set(FabricLoaderImpl.class, "configDir", FabricLoaderImpl.INSTANCE, folder.resolve("config"));

		set(PlayerList.class, "players", players, List.of(player("operator"), player("visitor")));
		server.setPlayerList(players);
		set(MinecraftServer.class, "running", server, true);
		Map<ResourceKey<Level>, ServerLevel> levels = new LinkedHashMap<>();
		for (ResourceKey<Level> dimension : List.of(Level.NETHER, Level.END)) levels.put(dimension, level(dimension));
		set(MinecraftServer.class, "levels", server, levels);
	}

	/** Other tests let areas run. */
	@AfterEach
	void forget() throws IOException {
		Files.deleteIfExists(file);
		Guard.start(file);
	}

	@Test
	void withoutAFaultTheServerGoesOn() {
		SafeStop.endTick(server);
		SafeStop.save(server);
		assertTrue(server.isRunning());
		assertEquals(List.of(), EVENTS);
	}

	@Test
	void afterASurpriseTheServerGoesOn() {
		Guard.report(Crossing.Kind.FAULT_A, () -> "a cow runs a command", null);
		SafeStop.endTick(server);
		SafeStop.endTick(server);
		SafeStop.save(server);
		assertTrue(server.isRunning());
		assertEquals(1, EVENTS.size(), EVENTS.toString());
		assertTrue(EVENTS.get(0).startsWith("operator: ") && EVENTS.get(0).contains("Nothing is damaged."), EVENTS.toString());
	}

	@Test
	void afterADamageItStops() {
		Guard.report(Crossing.Kind.FAULT_B, () -> "a cow changes a block", null);
		SafeStop.endTick(server);
		assertFalse(server.isRunning());
		assertEquals(1, EVENTS.size(), EVENTS.toString());
		assertTrue(EVENTS.get(0).startsWith("operator: ") && EVENTS.get(0).contains("saves everything and stops"), EVENTS.toString());
	}

	@Test
	void whoCannotBeToldChangesNothing() {
		set(PlayerList.class, "players", players, List.of(player("broken")));
		Guard.report(Crossing.Kind.FAULT_A, () -> "a cow runs a command", null);
		SafeStop.endTick(server);
		assertTrue(server.isRunning());

		Guard.report(Crossing.Kind.FAULT_B, () -> "a cow changes a block", null);
		SafeStop.endTick(server);
		assertFalse(server.isRunning());
	}

	/** The nether cannot be saved. In vanilla that is the end of the save. */
	@Test
	void whatCannotBeSavedDoesNotKeepTheRestFromIt() throws IOException {
		Guard.report(Crossing.Kind.FAULT_B, () -> "a cow changes a block", null);
		SafeStop.save(server);
		assertEquals(List.of("players", "players", "minecraft:the_end"), EVENTS);
		String text = Files.readString(file);
		assertTrue(text.contains("Not everything could be saved."), text);
		assertTrue(text.contains("The save of minecraft:the_nether was broken off: java.lang.IllegalStateException: a broken chunk"), text);
		assertTrue(text.contains("Failed to store chunk: java.io.IOException: the disk is full"), text);
	}

	/** The thread that the game joins when the program ends is the one that wants to end it. */
	@Test
	void theProgramEndsWithItsOwnExitCode() throws Exception {
		Process program = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-cp", System.getProperty("java.class.path"), SafeStopTest.class.getName(), file.toString())
				.redirectErrorStream(true).redirectOutput(folder.resolve("output.txt").toFile()).start();
		boolean isOver = program.waitFor(60, TimeUnit.SECONDS);
		program.destroyForcibly();
		String output = Files.readString(folder.resolve("output.txt"));
		assertTrue(isOver, output);
		assertEquals(75, program.exitValue(), output);
		assertTrue(Files.readString(file).contains("a cow changes a block"), output);
	}

	public static void main(String[] arguments) {
		Guard.start(Path.of(arguments[0]));
		Thread server = Thread.ofPlatform().unstarted(() -> {
			Guard.report(Crossing.Kind.FAULT_B, () -> "a cow changes a block", null);
			SafeStop.end();
		});
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try {
				server.join();
			} catch (InterruptedException e) {
				throw new IllegalStateException(e);
			}
		}));
		server.start();
	}

	/** An object of the game without all that its constructor does. */
	private static <T> T make(Class<T> type) {
		try {
			Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
			unsafe.setAccessible(true);
			return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static void set(Class<?> owner, String name, Object object, Object value) {
		try {
			Field field = owner.getDeclaredField(name);
			field.setAccessible(true);
			field.set(object, value);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	private static ServerPlayer player(String name) {
		Somebody player = make(Somebody.class);
		player.name = name;
		return player;
	}

	private static ServerLevel level(ResourceKey<Level> dimension) {
		SmallLevel level = make(SmallLevel.class);
		level.dimension = dimension;
		return level;
	}

	private static final class Somebody extends ServerPlayer {
		private String name;

		private Somebody() {
			super(null, null, null, null);
		}

		@Override
		public NameAndId nameAndId() {
			return new NameAndId(new UUID(0, 0), name);
		}

		@Override
		public void sendSystemMessage(Component message) {
			if (name.equals("broken")) throw new IllegalStateException("no connection");
			EVENTS.add(name + ": " + message.getString());
		}
	}

	private static final class Players extends DedicatedPlayerList {
		private Players() {
			super(null, null, null);
		}

		@Override
		public boolean isOp(NameAndId player) {
			return !player.name().equals("visitor");
		}

		@Override
		public void saveAll() {
			EVENTS.add("players");
		}
	}

	private static final class SmallLevel extends ServerLevel {
		private ResourceKey<Level> dimension;

		private SmallLevel() {
			super(null, null, null, null, null, null, false, 0, null, false, null);
		}

		@Override
		public ResourceKey<Level> dimension() {
			return dimension;
		}

		@Override
		public void save(@Nullable ProgressListener listener, boolean flush, boolean isOff) {
			if (dimension == Level.NETHER) throw new IllegalStateException("a broken chunk");
			EVENTS.add(dimension.location().toString());
			LogUtils.getLogger().error("Failed to store chunk", new IOException("the disk is full")); // the game tells nobody else
		}

		@Override
		public String toString() {
			return "a small level";
		}
	}
}
