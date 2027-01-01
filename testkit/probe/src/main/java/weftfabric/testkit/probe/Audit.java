/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import weftfabric.testkit.agent.Ledger;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Loads every class of the game and of all mods without running it, always in the same order, so that the ledger of the
 * agent covers everything and not only what a run happens to use. The game does not start afterwards.
 */
public final class Audit implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		if (Scenario.CURRENT == null || !Scenario.CURRENT.audit) {
			return;
		}

		ClassLoader loader = Audit.class.getClassLoader();
		Set<String> names = classNames();

		for (String name : names) {
			try {
				Class.forName(name, false, loader);
			} catch (Throwable problem) {
				Ledger.failed(name, problem); // for example a class that needs the client
			}
		}

		try {
			Ledger.write(Scenario.FOLDER.resolve("ledger.txt"), names);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}

		Runtime.getRuntime().halt(0);
	}

	private static Set<String> classNames() {
		Set<String> names = new TreeSet<>();

		for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
			if (mod.getMetadata().getType().equals("builtin") && !mod.getMetadata().getId().equals("minecraft")) {
				continue; // the JDK
			}

			for (Path root : mod.getRootPaths()) {
				try (Stream<Path> files = Files.walk(root)) {
					files.map(file -> root.relativize(file).toString().replace('\\', '/'))
							.filter(file -> file.endsWith(".class") && !file.startsWith("META-INF/") && !file.endsWith("-info.class"))
							.forEach(file -> names.add(file.substring(0, file.length() - ".class".length()).replace('/', '.')));
				} catch (IOException e) {
					throw new UncheckedIOException(e);
				}
			}
		}

		return names;
	}
}
