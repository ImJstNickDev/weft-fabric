/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import net.fabricmc.loader.api.FabricLoader;

/** What one run has to do, read from {@code weftkit/scenario.json}. The format is described in testkit/README.md. */
final class Scenario {
	/** Input and output of the probe, inside the run folder. */
	static final Path FOLDER = FabricLoader.getInstance().getGameDir().resolve("weftkit");
	/** Null in a normal server start: then this mod does nothing at all. */
	@Nullable
	static final Scenario CURRENT = read(FOLDER.resolve("scenario.json"));

	boolean audit;
	/** Nothing is repeatable and nothing waits: the game runs as on a real server, only the commands and the numbered items are left. */
	boolean free;
	boolean generate;
	boolean slowPools;
	boolean spareTime;
	long seed;
	int ticks;
	int fullEvery = 20;
	/** After this tick the process ends as if somebody had killed it. 0: never. */
	int die;
	/** Just before that it saves everything at once, so nothing may be missing or doubled afterwards. */
	boolean saveFirst;
	List<Area> areas = List.of();
	List<Box> boxes = List.of();
	/** Writes down which boxes lie in one area. */
	boolean countAreas;
	Map<String, String> players = Map.of();
	Map<Integer, List<String>> commands = Map.of();
	@Nullable
	Window trace;
	@Nullable
	Change disturb;
	/** With areas: area threads sleep now and then. */
	boolean stall;
	/** With areas: one in so many changes of a stack of items stops for a late call. 0: none. */
	int lateCalls;
	/** With areas: look for things that two areas touch in the same round. The agent needs the option of the same name. */
	boolean touches;

	private Scenario() {
	}

	@Nullable
	private static Scenario read(Path file) {
		if (!Files.exists(file)) {
			return null;
		}

		try (Reader reader = Files.newBufferedReader(file)) {
			JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();

			for (String key : json.keySet()) {
				Scenario.class.getDeclaredField(key); // a typo must not be ignored
			}

			return new Gson().fromJson(json, Scenario.class);
		} catch (IOException | ReflectiveOperationException e) {
			throw new IllegalStateException("cannot use " + file, e);
		}
	}

	/** Chunk coordinates, both corners belong to the area. The margin is the number of complete chunks around it, by default enough for a player. */
	record Area(String dimension, int[] from, int[] to, @Nullable Integer margin) {
	}

	/** Block coordinates, both corners belong to the box. */
	record Box(String name, String dimension, int[] from, int[] to) {
	}

	record Change(String kind, int tick) {
	}

	record Window(int from, int to) {
		boolean contains(int tick) {
			return tick >= from && tick <= to;
		}
	}
}
