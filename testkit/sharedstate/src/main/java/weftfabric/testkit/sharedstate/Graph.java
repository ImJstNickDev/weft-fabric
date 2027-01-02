/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

/** Which method calls which one in a walk. A lambda counts as called by the method that runs it and by the one that makes it. */
final class Graph {
	private final Map<MethodInfo, Set<MethodInfo>> calls = new HashMap<>();

	Graph(Walk walk) {
		Map<MethodInfo, Set<MethodInfo>> ended = new HashMap<>();
		walk.ends().forEach(end -> ended.computeIfAbsent(end.to(), key -> new HashSet<>()).add(end.from()));

		for (MethodInfo method : walk.reached()) {
			for (Calls.Use use : walk.uses(method)) {
				if (!ended.getOrDefault(method, Set.of()).contains(use.in())) add(use.in(), method);
			}
		}

		walk.ends().filter(end -> end.why().isExit()).forEach(end -> add(end.from(), end.to()));
	}

	private void add(MethodInfo from, MethodInfo to) {
		calls.computeIfAbsent(from, key -> new LinkedHashSet<>()).add(to);
	}

	/** What the method itself calls. */
	Set<MethodInfo> calls(MethodInfo method) {
		return calls.getOrDefault(method, Set.of());
	}

	/**
	 * A shortest way to each method that is wanted. The search does not go on behind those.
	 *
	 * @param isFollowed for each call, from the one method to the other
	 */
	List<List<MethodInfo>> ways(Collection<MethodInfo> starts, BiPredicate<MethodInfo, MethodInfo> isFollowed, Predicate<MethodInfo> isWanted) {
		Map<MethodInfo, MethodInfo> before = new HashMap<>();
		Deque<MethodInfo> open = new ArrayDeque<>();
		List<List<MethodInfo>> ways = new ArrayList<>();

		for (MethodInfo start : starts) {
			if (before.putIfAbsent(start, start) == null) open.add(start);
		}

		while (!open.isEmpty()) {
			MethodInfo method = open.poll();

			for (MethodInfo next : calls(method)) {
				if (before.containsKey(next) || !isFollowed.test(method, next)) continue;

				before.put(next, method);

				if (isWanted.test(next)) {
					ways.add(way(before, next));
				} else {
					open.add(next);
				}
			}
		}

		return ways;
	}

	private static List<MethodInfo> way(Map<MethodInfo, MethodInfo> before, MethodInfo end) {
		List<MethodInfo> way = new ArrayList<>(List.of(end));
		while (before.get(way.getFirst()) != way.getFirst()) way.addFirst(before.get(way.getFirst()));
		return way;
	}
}
