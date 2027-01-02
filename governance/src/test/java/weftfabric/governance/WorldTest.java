/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class WorldTest {
	@TempDir
	Path server;

	@ParameterizedTest
	@CsvSource({
			"'', from properties",
			"nogui, from properties",
			"--nogui --world b, b",
			"--world=b nogui, b",
			"-w b, b",
			"--universe saves, saves/from properties",
			"--uni saves --world b, saves/b",
			"--world ../b/./c, ../b/c",
			"--port 1 --serverId world, from properties",
	})
	public void findsTheWorldLikeTheGame(String arguments, String expected) throws IOException {
		Files.writeString(server.resolve("server.properties"), "level-name=from properties\n");
		World world = World.find(server, List.of(arguments.split(" ")));
		assertEquals(server.resolve(expected).normalize(), world.folder());
		assertEquals(expected.startsWith("..") ? world.folder().toString() : expected, world.entry());
	}

	@Test
	public void readsPropertiesLikeTheGame() throws IOException {
		assertEquals("world", World.find(server, List.of()).entry());

		for (var charset : List.of(StandardCharsets.UTF_8, StandardCharsets.ISO_8859_1)) {
			Files.writeString(server.resolve("server.properties"), "level-name=città", charset);
			assertEquals("città", World.find(server, List.of()).entry());
		}
	}

	/** The game knows nothing about the folder of the mods. */
	@Test
	public void looksWhereTheGameRuns() throws IOException {
		Path mods = Files.createDirectory(server.resolve("mods and config"));
		Files.createDirectory(server.resolve("world"));
		Files.createFile(server.resolve("world/level.dat"));
		World world = World.find(server, List.of());
		assertNotNull(world.check(mods));

		Files.createDirectories(mods.resolve("config/weft-fabric"));
		Files.writeString(mods.resolve("config/weft-fabric/accepted-worlds.txt"), "world");
		assertNull(world.check(mods));
	}

	@ParameterizedTest
	@CsvSource({"'', ./", "#1, ./#1"})
	public void canAcceptWorldsWithOddNames(String name, String expected) throws IOException {
		Files.writeString(server.resolve("server.properties"), "level-name=" + name);
		World world = World.find(server, List.of());
		Files.createDirectories(world.folder());
		Files.createFile(world.folder().resolve("level.dat"));
		assertEquals(expected, world.entry());

		String refusal = world.check(server);
		assertTrue(refusal.lines().anyMatch(expected::equals), refusal);
		Files.createDirectories(server.resolve("config/weft-fabric"));
		Files.writeString(server.resolve("config/weft-fabric/accepted-worlds.txt"), expected);
		assertNull(world.check(server));
	}

	@ParameterizedTest
	@CsvSource({"level.dat", "level.dat_old"})
	public void keepsAnExistingWorldClosedUntilItIsAccepted(String file) throws IOException {
		Files.createDirectory(server.resolve("old world"));
		Files.createFile(server.resolve("old world").resolve(file));
		World world = World.find(server, List.of("--world", "old world"));

		String refusal = world.check(server);
		assertTrue(refusal.lines().anyMatch("old world"::equals), refusal);

		Path accepted = server.resolve("config/weft-fabric/accepted-worlds.txt");
		Files.createDirectories(accepted.getParent());
		Files.writeString(accepted, "# comment\nother\n");
		assertEquals(refusal, world.check(server));
		Files.writeString(accepted, "# comment\nother\n ./old world/ \n");
		assertNull(world.check(server));
	}

	@Test
	@Timeout(10)
	public void acceptsANewWorldOnceItExists() throws Exception {
		Path accepted = server.resolve("config/weft-fabric/accepted-worlds.txt");
		World world = World.find(server, List.of());
		assertNull(world.check(server));
		assertTrue(Files.notExists(accepted));

		Files.createDirectory(server.resolve("world"));
		Files.createFile(server.resolve("world/level.dat"));
		while (Files.notExists(accepted) || !Files.readString(accepted).endsWith("world\n")) Thread.sleep(20);
		assertNull(world.check(server));
	}

	/** The list for areas is another one, because they need another backup. The server runs without the line, only on one thread. */
	@Test
	public void asksAgainBeforeAreasRunInAnExistingWorld() throws IOException {
		Files.createDirectory(server.resolve("old world"));
		Files.createFile(server.resolve("old world/level.dat"));
		Files.createDirectories(server.resolve("config/weft-fabric"));
		Files.writeString(server.resolve("config/weft-fabric/accepted-worlds.txt"), "old world\n");
		World world = World.find(server, List.of("--world", "old world"));
		assertNull(world.check(server));

		String refusal = world.checkForAreas(server);
		Path accepted = server.resolve("config/weft-fabric/accepted-worlds-areas.txt");
		assertTrue(refusal.lines().anyMatch("old world"::equals), refusal);
		assertTrue(refusal.contains("backup of the folder " + server.resolve("old world")) && refusal.contains(accepted.toString()), refusal);
		assertTrue(Files.notExists(accepted));

		Files.writeString(accepted, "other\n./old world\n");
		assertNull(world.checkForAreas(server));
	}

	@Test
	public void areasMayRunInAWorldThatThisServerMakes() throws IOException {
		World world = World.find(server, List.of());
		Files.createDirectory(server.resolve("world"));
		Files.createFile(server.resolve("world/level.dat")); // the game makes it before it asks
		assertNull(world.checkForAreas(server));

		Path accepted = server.resolve("config/weft-fabric/accepted-worlds-areas.txt");
		assertTrue(Files.readString(accepted).endsWith("world\n"));
		assertNull(World.find(server, List.of()).checkForAreas(server), "and after the next start");
	}
}
