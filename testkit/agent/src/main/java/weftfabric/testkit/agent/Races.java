/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import weftfabric.testkit.agent.Touch.Place;

/**
 * What {@link Touch} has found, with the stacks of both areas. When a race shows up, the first area is long gone, so its stack
 * is only known if the field was watched. From the first race on it is. If the race never comes back, the same run has to be
 * repeated with {@link #WANTED}: it does the same again.
 */
public final class Races {
	/** In place of a field: nobody knows where a collection came from. */
	static final int UNKNOWN = 0;
	/** The names of fields that are watched from the start, one per line. */
	private static final Path WANTED = Path.of("weftkit/watch.txt");
	/** So many races of one field get a stack. After that they are only counted. */
	private static final int MOST_STACKS = 400;
	private static final int FRAMES = 40;
	/** Everything in front of a stack that only says how a collection or our own code works. */
	private static final List<String> INSIDE = List.of("weftfabric.testkit.agent.", "java.", "it.unimi.dsi.fastutil.");
	/** Whoever loads a class or makes a lambda. The JVM and the loader have locks of their own for that. */
	private static final List<String> LOADING = List.of("java.lang.ClassLoader", "java.lang.invoke.MethodHandleNatives", "java.lang.invoke.LambdaMetafactory");

	private static final Map<String, Integer> NUMBERS = new HashMap<>();
	private static final List<String> NAMES = new ArrayList<>();
	private static final Set<String> WATCHED_FROM_START = readWanted();
	/** For every field: whether its uses are remembered, how often there was a race, and how many of these were looked at. */
	private static boolean[] watched = new boolean[1 << 12];
	private static int[] times = new int[watched.length], looked = new int[watched.length];

	/** Who has used the watched fields in this round. */
	private static final Map<Place, List<Use>> USES = new HashMap<>();
	private static final Map<String, Race> FOUND = new LinkedHashMap<>();

	static {
		number("unknown collection");
	}

	private Races() {
	}

	private record Use(int mark, Throwable stack) {
		private String describe() {
			return "area " + Touch.areaOf(mark) + (Touch.isWrite(mark) ? " writes\t" : " reads\t") + frames(stack).stream().limit(FRAMES).collect(Collectors.joining(" < "));
		}
	}

	private record Race(String field, int round, String first, String second) {
	}

	private static Set<String> readWanted() {
		try {
			return Files.exists(WANTED) ? new HashSet<>(Files.readAllLines(WANTED)) : Set.of();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	/** The number that stands for a field in the code that is woven in. Classes are loaded by several threads. */
	static synchronized int number(String field) {
		Integer known = NUMBERS.get(field);
		if (known != null) return known;

		int number = NAMES.size();
		NAMES.add(field);
		NUMBERS.put(field, number);

		if (number == watched.length) {
			times = Arrays.copyOf(times, number * 2);
			looked = Arrays.copyOf(looked, number * 2);
			watched = Arrays.copyOf(watched, number * 2);
		}

		watched[number] = WATCHED_FROM_START.contains(field);
		return number;
	}

	private static synchronized String name(int field) {
		return NAMES.get(field);
	}

	static boolean isWatched(int field) {
		return watched[field];
	}

	static void startRound() {
		if (!USES.isEmpty()) USES.clear();
	}

	/** Keeps the stack of the first use of every area, and that of its first change. */
	static void remember(Object object, int field, int mark) {
		if (!watched[field]) return;

		List<Use> uses = USES.computeIfAbsent(new Place(object, field), key -> new ArrayList<>());
		if (uses.stream().noneMatch(use -> use.mark == mark || use.mark == (mark | 1))) uses.add(new Use(mark, new Throwable()));
	}

	/** This use of a field fits none that another area has made before. */
	static void found(Object object, int field, int mark) {
		times[field]++;
		if (looked[field] == MOST_STACKS) return;

		Use second = new Use(mark, new Throwable());
		if (isLoading(second)) return;

		looked[field]++;
		List<Use> others = USES.getOrDefault(new Place(object, field), List.of()).stream().filter(use -> Touch.areaOf(use.mark) != Touch.areaOf(mark)).toList();
		Use first = others.stream().filter(use -> Touch.isWrite(use.mark)).findFirst().orElse(others.isEmpty() ? null : others.get(0));
		watched[field] = looked[field] < MOST_STACKS;
		if (first != null && isLoading(first)) return;

		String name = name(field);
		FOUND.putIfAbsent(name + " " + place(second) + (first == null ? "" : " " + place(first)),
				new Race(name, Touch.round(), first == null ? "\t" : first.describe(), second.describe()));
	}

	private static boolean isLoading(Use use) {
		return Arrays.stream(use.stack.getStackTrace()).anyMatch(frame -> LOADING.stream().anyMatch(frame.getClassName()::startsWith));
	}

	/** The code of the game or of a mod that did it. */
	private static String place(Use use) {
		return frames(use.stack).stream().filter(frame -> INSIDE.stream().noneMatch(frame::startsWith)).findFirst().orElse("");
	}

	/** Without our own calls. */
	private static List<String> frames(Throwable stack) {
		return Arrays.stream(stack.getStackTrace())
				.filter(frame -> !frame.getClassName().startsWith("weftfabric.testkit.agent.") && !frame.getMethodName().startsWith(TouchedClasses.OURS))
				.map(frame -> frame.getClassName() + "." + frame.getMethodName()).toList();
	}

	/**
	 * One line per race: the field, how often it happened in this field, the round, then what the first area did and its stack, and the
	 * same for the second one. The stack of the first area is empty if nobody watched the field yet.
	 */
	public static List<String> report() {
		Set<String> complete = FOUND.values().stream().filter(race -> !race.first.isBlank()).map(Race::field).collect(Collectors.toSet());
		return FOUND.values().stream().filter(race -> !race.first.isBlank() || !complete.contains(race.field))
				.map(race -> String.join("\t", race.field, String.valueOf(times[NUMBERS.get(race.field)]), String.valueOf(race.round), race.first, race.second)).toList();
	}
}
