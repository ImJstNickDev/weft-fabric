/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Everything that one feature wants changed in the final code, with what was found there. */
final class SharedChanges {
	/**
	 * What the final code of one class does with a member. Code of ours is not in there.
	 *
	 * @param places the reads of CONTEXT, and for everything else what {@link SharedMember#count} counts
	 * @param writes only for CONTEXT
	 * @param problems why the class cannot be changed as it was declared
	 */
	record Found(List<String> places, List<String> writes, List<String> problems) {
		Found() {
			this(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
		}

		boolean isEmpty() {
			return places.isEmpty() && writes.isEmpty() && problems.isEmpty();
		}
	}

	/** By member and then by class name with dots. Classes that were not made yet are in there too. */
	private final Map<SharedMember, Map<String, Found>> found = new LinkedHashMap<>();

	boolean isEmpty() {
		return found.isEmpty();
	}

	Set<SharedMember> members() {
		return found.keySet();
	}

	/** The class has the member or uses it. */
	void add(SharedMember member, String className) {
		found.computeIfAbsent(member, key -> new TreeMap<>()).put(className, new Found());
	}

	/** A class can be made more than once. Only its last result counts. */
	void put(SharedMember member, String className, Found result) {
		if (found.get(member).containsKey(className) || !result.isEmpty()) found.get(member).put(className, result);
	}

	/** The declarations that concern a class, for messages about this class. Empty if there are none. */
	String about(String className) {
		String ret = found.entrySet().stream().filter(entry -> entry.getValue().containsKey(className)).map(entry -> entry.getKey().toString()).collect(Collectors.joining(", "));
		return ret.isEmpty() ? "" : " (" + ret + ')';
	}

	/** Everything that is not as it was declared, also every wrong number. Only makes sense when all classes are made. */
	List<String> problems() {
		List<String> ret = new ArrayList<>();

		found.forEach((member, classes) -> {
			List<String> places = all(classes.values(), Found::places);
			List<String> writes = all(classes.values(), Found::writes);
			all(classes.values(), Found::problems).forEach(problem -> ret.add(member + ": " + problem));
			if (places.size() != member.count()) ret.add(member + ": " + what(member) + ": " + places.size() + " instead of " + member.count() + list(places));
			if (writes.size() != member.writes()) ret.add(member + ": writes: " + writes.size() + " instead of " + member.writes() + list(writes));
		});

		return ret;
	}

	/** All changes with the places, one per line, for features.txt. */
	List<String> lines() {
		List<String> ret = new ArrayList<>();

		found.forEach((member, classes) -> {
			ret.add(member.toString());
			all(classes.values(), Found::places).forEach(place -> ret.add('\t' + what(member) + ": " + place));
			all(classes.values(), Found::writes).forEach(place -> ret.add("\twrites: " + place));
		});

		return ret;
	}

	private static List<String> all(Collection<Found> results, Function<Found, List<String>> which) {
		return results.stream().flatMap(result -> which.apply(result).stream()).toList();
	}

	private static String list(List<String> places) {
		return places.isEmpty() ? "" : ", in " + String.join(", ", places);
	}

	private static String what(SharedMember member) {
		return switch (member.treatment()) {
		case LOCK -> "methods of mods inside";
		case CONTEXT -> "reads";
		case THREAD -> "questions for the current thread";
		case REPLACE, CHECK -> "writes";
		};
	}
}
