/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import org.objectweb.asm.Opcodes;

/**
 * The locks that code of the game and of mods takes itself: methods and blocks with {@code synchronized}, objects of {@code java.util.concurrent.locks}, and
 * maps for several threads, which hold a part of themselves while they ask for a new value.
 */
final class HeldLocks {
	private static final Pattern TAKES_LOCK = Pattern.compile("java/util/concurrent/(locks/.*\\.(lock|lockInterruptibly|tryLock)|Semaphore\\.(acquire|tryAcquire)\\w*)");
	private static final Pattern GIVES_LOCK_BACK = Pattern.compile("java/util/concurrent/(locks/.*\\.unlock\\w*|Semaphore\\.release)");
	private static final Pattern ASKS_FOR_VALUE = Pattern.compile(".*Map\\.(compute\\w*|merge)|com/(google/common|github/benmanes/caffeine)/cache/\\w+\\.(get\\w*|compute\\w*|merge)");
	private static final Pattern FOR_SEVERAL_THREADS = Pattern.compile("java/util/concurrent/.*|com/google/common/cache/.*|com/github/benmanes/.*");

	private HeldLocks() {
	}

	/**
	 * Each method that holds a lock for a while, with everything that it calls in that time.
	 *
	 * @param isConcurrent whether several threads use the map in this field, now or when the engine is ready
	 */
	static Map<MethodInfo, Set<MethodInfo>> in(Recording recording, Walk walk, Graph graph, Predicate<FieldInfo> isConcurrent) {
		Map<MethodInfo, Set<MethodInfo>> found = new LinkedHashMap<>();

		for (MethodInfo method : walk.reached()) {
			if (method.body == null) continue;

			boolean always = (method.access & Opcodes.ACC_SYNCHRONIZED) != 0;
			int from = Math.min(first(method, TAKES_LOCK), method.body.lockedFrom < 0 ? Integer.MAX_VALUE : method.body.lockedFrom);
			int to = Math.max(last(method, GIVES_LOCK_BACK), method.body.lockedTo);
			Set<MethodInfo> inside = new LinkedHashSet<>();

			for (Body.Call call : method.body.calls.values()) {
				boolean asks = ASKS_FOR_VALUE.matcher(call.owner() + "." + call.name()).matches() && isForSeveral(recording, call, isConcurrent);
				if (always || asks || call.at() > from && call.at() < to) inside.addAll(walk.targets(method, call));
			}

			inside.retainAll(graph.calls(method));
			if (!inside.isEmpty()) found.put(method, inside);
		}

		return found;
	}

	private static int first(MethodInfo method, Pattern name) {
		return calls(method, name).min().orElse(Integer.MAX_VALUE);
	}

	/** A method can also give the lock to the one who called it. */
	private static int last(MethodInfo method, Pattern name) {
		return calls(method, name).max().orElse(first(method, TAKES_LOCK) == Integer.MAX_VALUE ? -1 : Integer.MAX_VALUE);
	}

	private static IntStream calls(MethodInfo method, Pattern name) {
		return method.body.calls.values().stream().filter(call -> name.matcher(call.owner() + "." + call.name()).matches()).mapToInt(Body.Call::at);
	}

	private static boolean isForSeveral(Recording recording, Body.Call call, Predicate<FieldInfo> isConcurrent) {
		if (FOR_SEVERAL_THREADS.matcher(call.owner()).matches()) return true;

		for (Origin origin : call.arguments()[0].from) {
			FieldInfo field = origin instanceof Origin.Kept kept ? recording.field(kept.owner(), kept.name()) : null;
			if (field != null && isConcurrent.test(field)) return true;
		}

		return false;
	}
}
