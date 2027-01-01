/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Writes down in readable form what happens in the ticks of the trace window. Each line has the tick, the place, what
 * happened and the code that did it. The events of a tick come in their real order, then everything whose state changed.
 */
final class Trace {
	private static final int FRAMES = 8;
	/** Longer arrays of numbers are only written as a hash. */
	private static final int SHOWN = 16;
	private static final StackWalker WALKER = StackWalker.getInstance();

	private static final Map<String, String> CHANGED = new TreeMap<>();
	private static final Map<String, String> KNOWN = new HashMap<>();
	private static PrintWriter output;
	private static int tick;
	private static boolean active;

	private Trace() {
	}

	static boolean isActive() {
		return active;
	}

	static void begin(int number) throws IOException {
		if (Scenario.CURRENT.trace == null || !Scenario.CURRENT.trace.contains(number)) {
			return;
		}

		if (output == null) {
			output = new PrintWriter(Files.newBufferedWriter(Scenario.FOLDER.resolve("trace.txt")));
		}

		tick = number;
		active = true;
	}

	static void event(String place, String text) {
		event(place, text, FRAMES);
	}

	/** With fewer lines of the stack, for events that happen thousands of times per tick. */
	static void event(String place, String text, int frames) {
		output.println(tick + "\t" + place + "\t" + text + "\t" + cause(frames));
	}

	/** Remembers the state of one thing after the tick. It is written if it is not the same as after the tick before. */
	static void state(String place, String name, String text) {
		String key = place + "\t" + name;

		if (!text.equals(KNOWN.put(key, text))) {
			CHANGED.put(key, text);
		}
	}

	static void end() {
		if (!active) {
			return;
		}

		CHANGED.forEach((key, text) -> output.println(tick + "\t" + key + ":" + text + "\t"));
		CHANGED.clear();
		output.flush();
		active = false;
	}

	static String text(Tag tag) {
		if (tag instanceof CompoundTag compound) {
			return compound.entrySet().stream().sorted(Map.Entry.comparingByKey()).map(entry -> entry.getKey() + ":" + text(entry.getValue()))
					.collect(Collectors.joining(",", "{", "}"));
		} else if (tag instanceof ListTag list) {
			return list.stream().map(Trace::text).collect(Collectors.joining(",", "[", "]"));
		} else if (tag instanceof CollectionTag array && array.size() > SHOWN) {
			return "[" + array.size() + " numbers, hash " + Long.toHexString(Hash.of(tag)) + "]";
		} else {
			return tag.toString();
		}
	}

	private static String cause(int limit) {
		return WALKER.walk(frames -> frames
				.filter(frame -> !frame.getClassName().startsWith("weftfabric.testkit.") && !frame.getMethodName().contains("weft$") && !frame.getMethodName().contains("weft-testkit-probe"))
				.limit(limit)
				.map(frame -> frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber())
				.collect(Collectors.joining(" < ")));
	}
}
