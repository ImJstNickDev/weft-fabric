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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Checks that nobody can wait for ever, and that no lock is forgotten.
 *
 * <p>An area that ends its turn, or asks for a chunk, waits until all other areas stand. If it had a lock, an area that wants the same lock would never
 * stand. So nothing that runs inside a lock may get that far or want another lock.
 */
final class LockCheck {
	private static final Set<String> CONCURRENT = Set.of("concurrent", "already safe", "lock");

	/** What a row was used for, to find out whether it is still needed and whether the code is the one that was read. */
	private static final class Found {
		final Set<MethodInfo> code = new LinkedHashSet<>();
		final Set<String> lines = new TreeSet<>();
	}

	private final Scan scan;
	private final Names names;
	private final Table table;
	private final Locks locks;
	private final Graph graph;
	private final Set<MethodInfo> exits = new LinkedHashSet<>();
	private final Map<String, Set<MethodInfo>> locked = new LinkedHashMap<>();
	private final Map<Locks.Rule, Found> found = new HashMap<>();
	final List<String> problems = new ArrayList<>();

	LockCheck(Scan scan, Table table, Locks locks) {
		this.scan = scan;
		this.names = scan.names;
		this.table = table;
		this.locks = locks;
		this.graph = new Graph(scan.walk);
		problems.addAll(locks.problems);
		findMethods();
		locked.forEach((lock, methods) -> findWaysOut(lock, methods, method -> isOut(lock, method) || isBlind(method)));
		HeldLocks.in(scan.recording, scan.walk, graph, this::isForSeveral).forEach(this::findWaysOut);
		findForgotten();
		checkRows();
	}

	private void findMethods() {
		scan.walk.ends().filter(end -> end.why().isExit()).forEach(end -> exits.add(end.to()));

		for (MethodInfo method : scan.walk.reached()) {
			for (Locks.Rule rule : locks.all("exit", "lock")) {
				if (!rule.isMeant(names, method)) continue;

				found(rule);

				if (rule.row().kind().equals("exit")) {
					exits.add(method);
				} else {
					locked.computeIfAbsent(rule.row().lock(), key -> new LinkedHashSet<>()).add(method);
				}
			}
		}
	}

	private Found found(Locks.Rule rule) {
		return found.computeIfAbsent(rule, key -> new Found());
	}

	/** Whether the turn can end or wait in this method, or it wants another lock. */
	private boolean isOut(String lock, MethodInfo method) {
		return exits.contains(method) || locked.entrySet().stream().anyMatch(other -> !other.getKey().equals(lock) && other.getValue().contains(method));
	}

	/** Whether nobody knows what runs in this method. */
	private boolean isBlind(MethodInfo method) {
		return scan.blind.getOrDefault(method, Set.of()).stream().anyMatch(kind -> !kind.equals(BlindSpots.THREAD));
	}

	/** Whether several threads use the map in this field, now or when the engine is ready. */
	private boolean isForSeveral(FieldInfo field) {
		Table.Row row = table.find(names.of(field.owner().name), names.of(field));
		return row != null && CONCURRENT.contains(row.treatment());
	}

	/** The same for a lock that code of the game or a mod takes itself. Its name is that of the method. */
	private void findWaysOut(MethodInfo method, Set<MethodInfo> inside) {
		if (isLocked(method)) return;

		String lock = names.of(method);
		Set<MethodInfo> starts = new LinkedHashSet<>();

		for (MethodInfo called : inside) {
			if (isRead(lock, method, called)) continue;

			if (isOut(lock, called)) {
				addWay(lock, List.of(method, called));
			} else {
				starts.add(called);
			}
		}

		findWaysOut(lock, starts, called -> isOut(lock, called));
	}

	private void findWaysOut(String lock, Collection<MethodInfo> starts, Predicate<MethodInfo> isOut) {
		for (List<MethodInfo> way : graph.ways(starts, (from, to) -> !isRead(lock, from, to), isOut)) {
			addWay(lock, way);
		}
	}

	private void addWay(String lock, List<MethodInfo> way) {
		MethodInfo last = way.getLast();
		String what = exits.contains(last) ? "the turn can end or wait" : isOut(lock, last) ? "another lock is wanted" : "nobody knows what runs";
		problems.add(what + " while this is locked: " + lock + "\n  " + way.stream().map(names::of).collect(Collectors.joining("\n    > ")));
	}

	/** Whether somebody has read this call and knows that it is no way out. */
	private boolean isRead(String lock, MethodInfo from, MethodInfo to) {
		for (Locks.Rule rule : locks.all("read")) {
			if (!rule.isFor(lock) || !rule.isMeant(names, from, to)) continue;

			found(rule).code.add(from);
			found(rule).lines.add(names.of(to));
			return true;
		}

		return false;
	}

	/** Every method that uses a field with a lock, although nobody has the lock. */
	private void findForgotten() {
		Set<String> guarded = scan.findings().stream().filter(finding -> {
			Table.Row row = table.find(finding.type, finding.member);
			return row != null && row.treatment().equals("lock");
		}).map(Finding::toString).collect(Collectors.toSet());

		Map<MethodInfo, MethodInfo> unlocked = unlocked();

		for (MethodInfo method : unlocked.keySet()) {
			if (method.body == null || method.name.startsWith("<")) continue;

			Set<String> used = method.body.fields.stream().map(this::name).filter(guarded::contains).collect(Collectors.toCollection(TreeSet::new));
			if (used.isEmpty()) continue;

			List<String> way = new ArrayList<>();
			for (MethodInfo step = method; step != null; step = unlocked.get(step)) way.addFirst(names.of(step));
			problems.add("nobody has the lock for " + String.join(", ", used) + "\n  " + String.join("\n    > ", way));
		}
	}

	private Set<String> callers(MethodInfo method) {
		return scan.walk.callers(method).stream().map(names::of).collect(Collectors.toCollection(TreeSet::new));
	}

	private String name(String field) {
		int dot = field.lastIndexOf('.');
		FieldInfo info = scan.recording.field(field.substring(0, dot), field.substring(dot + 1));
		return info == null ? "" : names.of(info.owner().name) + " " + names.of(info);
	}

	/** Everything that can run while nobody has a lock, without what somebody has read and found right. With who calls it. */
	private Map<MethodInfo, MethodInfo> unlocked() {
		Map<MethodInfo, List<MethodInfo>> calls = new HashMap<>();
		Map<MethodInfo, MethodInfo> reached = new LinkedHashMap<>();
		Deque<MethodInfo> open = new ArrayDeque<>();

		for (MethodInfo method : scan.walk.reached()) {
			Set<MethodInfo> callers = scan.walk.callers(method);
			callers.forEach(caller -> calls.computeIfAbsent(caller, key -> new ArrayList<>()).add(method));
			if (!callers.isEmpty()) continue;

			reached.put(method, null);
			open.add(method);
		}

		while (!open.isEmpty()) {
			MethodInfo method = open.poll();

			for (MethodInfo called : calls.getOrDefault(method, List.of())) {
				if (reached.containsKey(called) || isLocked(called) || isRead(called)) continue;

				reached.put(called, method);
				open.add(called);
			}
		}

		return reached;
	}

	private boolean isLocked(MethodInfo method) {
		return locked.values().stream().anyMatch(methods -> methods.contains(method));
	}

	/** Whether somebody knows that the method, and what it calls, needs no lock. */
	private boolean isRead(MethodInfo method) {
		for (Locks.Rule rule : locks.all("without")) {
			if (!rule.isMeant(names, method)) continue;

			found(rule).code.add(method);
			found(rule).lines.addAll(callers(method));
			return true;
		}

		return false;
	}

	private void checkRows() {
		Fingerprint fingerprint = new Fingerprint();

		for (Locks.Rule rule : locks.all(Locks.KINDS.toArray(String[]::new))) {
			Locks.Row row = rule.row();
			Found used = found.get(rule);

			if (used == null) {
				problems.add("no turn gets to this any more, so the row can go:\n  " + row);
				continue;
			}

			String hash = used.code.isEmpty() ? "" : fingerprint.of(used.code, used.lines);

			if (!hash.equals(row.hash())) {
				problems.add("somebody has to read this again, the code or its callers have changed:\n  " + new Locks.Row(row.kind(), row.lock(), row.type(), row.methods(), row.calls(), row.reason(), hash)
						+ "\n  code: " + used.code.stream().map(names::of).sorted().distinct().collect(Collectors.joining(", ")) + "\n  with: " + String.join(", ", used.lines));
			}
		}
	}
}
