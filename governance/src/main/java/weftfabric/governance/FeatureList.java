/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

import net.fabricmc.loader.impl.lib.gson.JsonReader;
import net.fabricmc.loader.impl.lib.gson.JsonToken;

/** The content of {@code weft-fabric.features.json}, see docs/architecture.md. */
public record FeatureList(List<Feature> features) {
	public static final String FILE = "weft-fabric.features.json";

	public record Feature(String name, boolean onByDefault, String summary, List<String> mixins, String skips, String needsMod) { }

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
		String name = null, byDefault = null, summary = null, skips = null, needsMod = null;
		List<String> mixins = new ArrayList<>();
		reader.beginObject();

		while (reader.hasNext()) {
			String key = reader.nextName();

			switch (key) {
			case "name" -> name = reader.nextString();
			case "default" -> byDefault = reader.nextString();
			case "summary" -> summary = reader.nextString();
			case "skips" -> skips = readOptional(reader);
			case "needsMod" -> needsMod = readOptional(reader);
			case "mixins" -> {
				reader.beginArray();
				while (reader.hasNext()) mixins.add(reader.nextString());
				reader.endArray();
			}
			default -> throw new IOException("unknown key " + key + " in " + FILE);
			}
		}

		reader.endObject();
		if (name == null || summary == null || mixins.isEmpty()) throw new IOException("a feature in " + FILE + " needs name, summary and mixins");
		if (!"on".equals(byDefault) && !"off".equals(byDefault)) throw new IOException("feature " + name + ": default must be on or off");

		return new Feature(name, byDefault.equals("on"), summary, List.copyOf(mixins), skips, needsMod);
	}

	private static String readOptional(JsonReader reader) throws IOException {
		if (reader.peek() == JsonToken.NULL) {
			reader.nextNull();
			return null;
		}

		return reader.nextString();
	}
}
