/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.spongepowered.include.com.google.gson.Gson;
import org.spongepowered.include.com.google.gson.annotations.SerializedName;

/** The parts of a mixin config that decide what is applied on a server. */
record MixinConfigFile(String mod, String name, String packageName, String plugin, boolean required, int mixinPriority, int defaultRequire,
		String refmap, List<String> mixins) {
	private static final int DEFAULT_PRIORITY = 1000;
	private static final Gson GSON = new Gson();
	/** Stands for a config that code of a mod registers. */
	static final MixinConfigFile UNKNOWN = new MixinConfigFile("unknown", "not announced by any mod", null, null, false, DEFAULT_PRIORITY, 0, null, List.of());

	/** The names are those in the file. Mixin reads it with the same library, so nothing means something else to us. */
	private static final class Json {
		@SerializedName("package")
		private String packageName;
		private String plugin;
		private boolean required;
		private int mixinPriority = -1;
		private Injectors injectors;
		private String refmap;
		private List<String> mixins;
		private List<String> server;
	}

	private static final class Injectors {
		private int defaultRequire;
	}

	private static final class Refmap {
		private Map<String, Map<String, String>> mappings;
	}

	static MixinConfigFile read(String mod, String name, byte[] file) {
		Json json = parse(file, Json.class);
		String packageName = json.packageName != null && json.packageName.endsWith(".") ? json.packageName.substring(0, json.packageName.length() - 1) : json.packageName;
		int mixinPriority = json.mixinPriority < 0 ? DEFAULT_PRIORITY : json.mixinPriority;
		int defaultRequire = json.injectors == null ? 0 : json.injectors.defaultRequire;
		List<String> mixins = Stream.of(json.mixins, json.server).filter(Objects::nonNull).flatMap(List::stream).filter(Objects::nonNull).toList();
		return new MixinConfigFile(mod, name, packageName, json.plugin, json.required, mixinPriority, defaultRequire, json.refmap, mixins);
	}

	/** Returns which names a build tool changed: mixin class with slashes, then name in the source, then name at run time. */
	static Map<String, Map<String, String>> readRefmap(byte[] file) {
		Refmap refmap = parse(file, Refmap.class);
		return refmap.mappings == null ? Map.of() : refmap.mappings;
	}

	private static <T> T parse(byte[] file, Class<T> type) {
		return GSON.fromJson(new StringReader(new String(file, StandardCharsets.UTF_8)), type);
	}
}
