/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.ModContainerImpl;

/** The files of one mod. Read directly, because the class loader must not define anything this early. */
record ModFiles(String id, String version, List<Path> roots, Collection<String> mixinConfigs) {
	static ModFiles of(ModContainerImpl mod) {
		return new ModFiles(mod.getMetadata().getId(), mod.getMetadata().getVersion().getFriendlyString(), mod.getRootPaths(), mod.getMetadata().getMixinConfigs(EnvType.SERVER));
	}

	/** Returns null if the mod has no such file. */
	byte[] read(String path) throws IOException {
		for (Path root : roots) {
			Path file = root.resolve(path);
			if (Files.exists(file)) return Files.readAllBytes(file);
		}

		return null;
	}

	byte[] readClass(String className) throws IOException {
		return read(className.replace('.', '/') + ".class");
	}
}
