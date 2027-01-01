/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.mistakes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Applies the mixins of some mistakes: all classes in the packages with the names that {@code -Dweftkit.mistake} gives. There are
 * commas between them, and the rare ones look like {@code name:200}, which means once in 200 chances.
 */
public final class Mistakes implements IMixinConfigPlugin {
	private static final Map<String, Integer> EVERY = Stream.of(System.getProperty("weftkit.mistake", System.getProperty("weftkit.mistakes", "")).split(","))
			.map(mistake -> mistake.split(":"))
			.collect(Collectors.toUnmodifiableMap(parts -> parts[0], parts -> parts.length > 1 ? Integer.parseInt(parts[1]) : 1));
	private static final String CLASS = ".class";

	static final Set<String> NAMES = EVERY.keySet();

	static int every(String name) {
		return EVERY.get(name);
	}

	@Override
	public List<String> getMixins() {
		return NAMES.stream().flatMap(name -> mixins(name).stream()).sorted().toList();
	}

	private static List<String> mixins(String name) {
		String folder = "weftfabric/testkit/mistakes/mixin/" + name;
		Path path = FabricLoader.getInstance().getModContainer("weft-testkit-mistakes").flatMap(mod -> mod.findPath(folder)).orElse(null);
		if (name.isEmpty() || path == null) throw new IllegalStateException("weft-testkit: there is no mistake with the name '" + name + "'");

		try (Stream<Path> files = Files.list(path)) {
			return files.map(file -> file.getFileName().toString())
					.filter(file -> file.endsWith(CLASS) && !file.contains("$"))
					.map(file -> name + "." + file.substring(0, file.length() - CLASS.length()))
					.toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	@Override
	public void onLoad(String mixinPackage) { }

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
}
