/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;

import net.fabricmc.loader.impl.util.log.Log;

/**
 * The world that the server is going to open. An existing one stays closed until its owner agreed.
 *
 * @param game where the game runs, which is not always the folder of the mods
 * @param isNew whether it was not there yet when the server started
 */
record World(Path game, Path folder, boolean isNew) {
	/** Finds it in the same way as the game. */
	static World find(Path game, List<String> gameArguments) throws IOException {
		String name = option(gameArguments, "world");
		if (name == null) name = readProperties(game.resolve("server.properties")).getProperty("level-name", "world");

		String universe = option(gameArguments, "universe");
		Path folder = absolute((universe == null ? game : game.resolve(universe)).resolve(name));
		return new World(game, folder, !exists(folder));
	}

	private static Path absolute(Path path) {
		return path.toAbsolutePath().normalize();
	}

	/** How accepted-worlds.txt names it: relative to the game if it is in there, and never like an empty line or a comment. */
	String entry() {
		Path parent = absolute(game);
		String ret = (folder.startsWith(parent) ? parent.relativize(folder) : folder).toString();
		return ret.isEmpty() || ret.startsWith("#") ? "./" + ret : ret;
	}

	/** Like the option parser of the game: one or two dashes, the value may follow a =, and a unique start is enough. */
	private static String option(List<String> arguments, String name) {
		for (int i = 0; i < arguments.size(); i++) {
			String[] parts = arguments.get(i).split("=", 2);
			String key = parts[0].replaceFirst("^--?", "");
			if (key.equals(parts[0]) || key.isEmpty() || !name.startsWith(key)) continue;
			if (parts.length == 2) return parts[1];
			if (i + 1 < arguments.size()) return arguments.get(i + 1);
		}

		return null;
	}

	private static Properties readProperties(Path file) throws IOException {
		Properties ret = new Properties();
		if (Files.notExists(file)) return ret;

		String text;

		try {
			text = Files.readString(file);
		} catch (CharacterCodingException e) {
			text = Files.readString(file, StandardCharsets.ISO_8859_1);
		}

		ret.load(new StringReader(text));
		return ret;
	}

	private static boolean exists(Path folder) {
		return Files.exists(folder.resolve("level.dat")) || Files.exists(folder.resolve("level.dat_old"));
	}

	private boolean isIn(ListFile accepted) throws IOException {
		return accepted.entries().stream().anyMatch(line -> absolute(game.resolve(line)).equals(folder));
	}

	/** Returns what the owner has to do before the server may start, or null if there is nothing to do. */
	String check(Path server) throws IOException {
		ListFile accepted = new ListFile(server.resolve("config/weft-fabric/accepted-worlds.txt"), "Worlds that weft-fabric may open. Make a backup of a world before you add it.");
		if (isIn(accepted)) return null;

		if (!exists(folder)) {
			Thread watcher = new Thread(() -> acceptWhenCreated(accepted), "weft-fabric new world");
			watcher.setDaemon(true);
			watcher.start();
			return null;
		}

		return """
				weft-fabric stops the server: the world "%s" already exists and nobody agreed yet to open it with weft-fabric. Nothing was opened or changed.
				1. Make a backup of the folder %s
				2. Add the next line to %s (create the file if it does not exist)
				%s
				3. Start the server again.
				To start without weft-fabric, use -Dweftfabric.mode=off.""".formatted(entry(), folder, accepted.path(), entry());
	}

	/**
	 * The same for areas that run side by side. They are newer than the rest, so the owner is asked for another backup. Only asked
	 * if they are on, and the server starts in any case.
	 */
	String checkForAreas(Path server) throws IOException {
		ListFile accepted = new ListFile(server.resolve("config/weft-fabric/accepted-worlds-areas.txt"), "Worlds in which areas may run side by side. Make a new backup of a world before you add it.");
		if (isIn(accepted)) return null;

		if (isNew) {
			accepted.add(entry(), "created by this server");
			return null;
		}

		return """
				weft-fabric does everything on one thread, because nobody agreed yet that areas run side by side in the world "%s".
				1. Stop the server and make a new backup of the folder %s
				2. Add the next line to %s (create the file if it does not exist)
				%s
				3. Start the server again.""".formatted(entry(), folder, accepted.path(), entry());
	}

	/** Not earlier: a new server stops at first to ask for the EULA, and that is when old worlds are copied into it. */
	private void acceptWhenCreated(ListFile accepted) {
		try {
			while (!exists(folder)) Thread.sleep(500);
			accepted.add(entry(), "created by this server");
		} catch (IOException | InterruptedException e) {
			Log.error(Governance.LOG, "weft-fabric could not add the new world to " + accepted.path(), e);
		}
	}
}
