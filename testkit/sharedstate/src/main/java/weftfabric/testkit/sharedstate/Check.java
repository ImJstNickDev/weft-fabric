/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Compares what a scan finds with what somebody has read and written down. */
final class Check {
	private static final int SHOWN = 12;

	private final Names names;
	private final Fingerprint fingerprint = new Fingerprint();
	private final String today = LocalDate.now().toString();
	final List<String> problems = new ArrayList<>();

	Check(Names names) {
		this.names = names;
	}

	/** Every field needs a row, every row a field, and the code must be the one that was read. */
	void fields(Scan scan, Table table) {
		problems.addAll(table.problems);
		Map<Table.Row, List<Finding>> found = new LinkedHashMap<>();

		for (Finding finding : scan.findings()) {
			Table.Row row = table.find(finding.type, finding.member);

			if (row == null) {
				problems.add(describeNew(finding, scan.walk));
			} else {
				found.computeIfAbsent(row, key -> new ArrayList<>()).add(finding);
			}
		}

		for (Table.Row row : table.rows()) {
			if (!found.containsKey(row)) {
				if (!row.isForRaces()) problems.add("no turn changes this any more, so the row can go:\n  " + row);
				continue;
			}

			String hash = hash(found.get(row), row.cover(), scan.walk);

			if (!hash.equals(row.hash())) {
				problems.add("this has changed since somebody read it on " + row.date() + ":\n  "
						+ new Table.Row(row.type(), row.member(), row.treatment(), row.reason(), today, hash) + details(row, found.get(row), scan.walk));
			}
		}
	}

	/** Every stop still has to end something. Where the reason is only true for those who call, they have to be the same and their code must not have changed. */
	void stops(Scan scan, Stops stops) {
		problems.addAll(stops.problems);
		Map<Stops.Stop, List<Walk.End>> ends = scan.walk.ends().collect(Collectors.groupingBy(Walk.End::why));

		for (Stops.Stop stop : stops.all()) {
			Stops.Row row = stop.row();
			List<Walk.End> found = ends.getOrDefault(stop, List.of());

			if (found.isEmpty()) {
				if (!stop.isExit()) problems.add("no turn gets to this stop any more, so the row can go:\n  " + row);
				continue;
			}

			Set<String> calls = found.stream().map(end -> names.of(end.from()) + " > " + names.of(end.to())).collect(Collectors.toCollection(TreeSet::new));
			String hash = row.callers().equals(Stops.ANYBODY) ? Stops.ANYBODY : fingerprint.of(found.stream().map(Walk.End::from).collect(Collectors.toSet()), calls);

			if (!hash.equals(row.callers())) {
				problems.add("the code that calls this is not the one for which somebody decided to stop here:\n  "
						+ new Stops.Row(row.type(), row.method(), row.kind(), row.reason(), row.from(), hash) + "\n  calls: " + shorten(calls.stream()));
			}
		}
	}

	private String hash(List<Finding> findings, Table.Cover cover, Walk walk) {
		Set<MethodInfo> code = new LinkedHashSet<>();
		Set<String> lines = new TreeSet<>();

		for (Finding finding : findings) {
			code.addAll(finding.code);
			lines.add(finding.member);
			if (cover == Table.Cover.ORIGIN) lines.addAll(finding.holders);
		}

		if (cover == Table.Cover.CALLERS) {
			for (MethodInfo method : List.copyOf(code)) {
				for (MethodInfo caller : walk.callers(method)) {
					code.add(caller);
					lines.add(names.of(caller) + " > " + names.of(method));
				}
			}
		}

		return fingerprint.of(code, lines);
	}

	private String describeNew(Finding finding, Walk walk) {
		List<Finding> only = List.of(finding);
		Table.Row row = new Table.Row(finding.type, finding.member, "?", "?", today, hash(only, Table.Cover.CODE, walk));
		return "no row for this (" + String.join(", ", finding.kinds) + "):\n  " + row
				+ "\n  number with a treatment that starts with \"own\": " + hash(only, Table.Cover.ORIGIN, walk)
				+ "\n  number with the treatment " + String.join(", ", Table.ABOUT_CALLERS) + ": " + hash(only, Table.Cover.CALLERS, walk)
				+ details(row, only, walk);
	}

	private String details(Table.Row row, List<Finding> findings, Walk walk) {
		StringBuilder text = new StringBuilder();
		if (row.member().equals("*")) text.append("\n  fields: ").append(shorten(findings.stream().map(finding -> finding.member)));
		text.append("\n  changed in: ").append(shorten(code(findings).map(names::of).distinct()));
		if (row.cover() == Table.Cover.CALLERS) text.append("\n  called by: ").append(shorten(code(findings).flatMap(method -> walk.callers(method).stream()).map(names::of).distinct().sorted()));
		Set<String> holders = findings.stream().flatMap(finding -> finding.holders.stream()).collect(Collectors.toCollection(TreeSet::new));
		if (!holders.isEmpty()) text.append("\n  the object comes from: ").append(shorten(holders.stream()));
		findings.stream().filter(finding -> !finding.path.isEmpty()).findFirst().ifPresent(finding -> text.append("\n  one way there: ").append(way(finding.path)));
		return text.toString();
	}

	private static Stream<MethodInfo> code(List<Finding> findings) {
		return findings.stream().flatMap(finding -> finding.code.stream());
	}

	private static String shorten(Stream<String> texts) {
		List<String> all = texts.toList();
		String shown = String.join(", ", all.subList(0, Math.min(SHOWN, all.size())));
		return all.size() > SHOWN ? shown + " and " + (all.size() - SHOWN) + " more" : shown;
	}

	private String way(List<MethodInfo> path) {
		return path.stream().map(names::of).collect(Collectors.joining("\n    > "));
	}
}
