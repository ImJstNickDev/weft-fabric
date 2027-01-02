/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.fabricmc.loader.impl.lib.gson.JsonReader;
import net.fabricmc.loader.impl.lib.gson.JsonToken;

/** The content of {@code weft-fabric.features.json}, see docs/architecture.md. */
public record FeatureList(List<Feature> features) {
	public static final String FILE = "weft-fabric.features.json";

	/**
	 * What the file says about one feature.
	 *
	 * @param shared classes that declare changes of the final code
	 * @param needsVersion the version of the needed mod that somebody has read
	 * @param parts what it changes in single mods
	 */
	public record Feature(String name, boolean onByDefault, String summary, List<String> mixins, List<String> shared, String skips, String needsMod, String needsVersion, List<Part> parts) {
		/** The same feature for a server with these mods: what it has for other mods is not there. */
		Feature with(Set<String> mods) {
			List<Part> installed = parts.stream().filter(part -> mods.contains(part.mod())).toList();
			List<String> mixins = new ArrayList<>(this.mixins), shared = new ArrayList<>(this.shared);

			for (Part part : installed) {
				mixins.addAll(part.mixins());
				shared.addAll(part.shared());
			}

			return new Feature(name, onByDefault, summary, List.copyOf(mixins), List.copyOf(shared), skips, needsMod, needsVersion, installed);
		}
	}

	/**
	 * What a feature changes in one mod. A server without the mod does not need it.
	 *
	 * @param version the version that somebody has read, only for the message
	 * @param code the classes that somebody has read, see {@link ModFiles#code}
	 */
	public record Part(String mod, String version, String code, List<String> mixins, List<String> shared) { }

	public static FeatureList read(Reader source) throws IOException {
		List<Feature> features = new ArrayList<>();

		try (JsonReader reader = new JsonReader(source)) {
			reader.beginObject();

			while (reader.hasNext()) {
				String key = reader.nextName();
				if (!key.equals("features")) throw new IOException("unknown key " + key + " in " + FILE);

				reader.beginArray();
				while (reader.hasNext()) features.add(readFeature(reader));
				reader.endArray();
			}

			reader.endObject();
		}

		return new FeatureList(List.copyOf(features));
	}

	private static Feature readFeature(JsonReader reader) throws IOException {
		String name = null, byDefault = null, summary = null, skips = null, needsMod = null, needsVersion = null;
		List<String> mixins = new ArrayList<>(), shared = new ArrayList<>();
		List<Part> parts = new ArrayList<>();
		reader.beginObject();

		while (reader.hasNext()) {
			String key = reader.nextName();

			switch (key) {
			case "name" -> name = reader.nextString();
			case "default" -> byDefault = reader.nextString();
			case "summary" -> summary = reader.nextString();
			case "skips" -> skips = readOptional(reader);
			case "needsMod" -> needsMod = readOptional(reader);
			case "needsVersion" -> needsVersion = readOptional(reader);
			case "mixins" -> readNames(reader, mixins);
			case "shared" -> readNames(reader, shared);
			case "mods" -> {
				reader.beginArray();
				while (reader.hasNext()) parts.add(readPart(reader));
				reader.endArray();
			}
			default -> throw new IOException("unknown key " + key + " in " + FILE);
			}
		}

		reader.endObject();
		if (name == null || summary == null) throw new IOException("a feature in " + FILE + " needs name and summary");
		if (!"on".equals(byDefault) && !"off".equals(byDefault)) throw new IOException("feature " + name + ": default must be on or off");
		if (needsVersion != null && needsMod == null) throw new IOException("feature " + name + ": needsVersion without needsMod");

		return new Feature(name, byDefault.equals("on"), summary, List.copyOf(mixins), List.copyOf(shared), skips, needsMod, needsVersion, List.copyOf(parts));
	}

	private static Part readPart(JsonReader reader) throws IOException {
		String mod = null, version = null, code = null;
		List<String> mixins = new ArrayList<>(), shared = new ArrayList<>();
		reader.beginObject();

		while (reader.hasNext()) {
			String key = reader.nextName();

			switch (key) {
			case "mod" -> mod = reader.nextString();
			case "version" -> version = reader.nextString();
			case "code" -> code = reader.nextString();
			case "mixins" -> readNames(reader, mixins);
			case "shared" -> readNames(reader, shared);
			default -> throw new IOException("unknown key " + key + " in " + FILE);
			}
		}

		reader.endObject();
		if (mod == null || version == null || code == null) throw new IOException("a mod in " + FILE + " needs mod, version and code");

		return new Part(mod, version, code, List.copyOf(mixins), List.copyOf(shared));
	}

	private static void readNames(JsonReader reader, List<String> names) throws IOException {
		reader.beginArray();
		while (reader.hasNext()) names.add(reader.nextString());
		reader.endArray();
	}

	private static String readOptional(JsonReader reader) throws IOException {
		if (reader.peek() == JsonToken.NULL) {
			reader.nextNull();
			return null;
		}

		return reader.nextString();
	}
}
