/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** The file stops.tsv: calls where the walk ends, each with the reason why somebody decided this. */
final class Stops {
	/** Why no area runs the code behind such a call. The words are explained in docs/testing.md. */
	static final Set<String> KINDS = Set.of("exit", "fault", "alone turn", "only at rest", "at start", "never", "exception", "quiet", "note", "worker");
	/** Instead of the number of the callers: the reason is true whoever calls. */
	static final String ANYBODY = "-";

	/** One row. {@code type} can end with a plus for every class that extends or implements it; {@code from} is empty if it does not matter who calls. */
	record Row(String type, String method, String kind, String reason, String from, String callers) {
		@Override
		public String toString() {
			return String.join("\t", type, method, kind, reason, from, callers);
		}
	}

	/** A row that is ready to be compared. */
	record Stop(Row row, Pattern type, boolean andBelow, Pattern method, Pattern from) {
		/** Whether the call never happens on this server, so that also nothing comes back from it. */
		boolean isNever() {
			return row.kind.equals("never") || row.kind.equals("exception");
		}

		/** Whether the call ends the turn of the area, or stops all areas. */
		boolean isExit() {
			return row.kind.equals("exit") || row.kind.equals("fault");
		}
	}

	private final List<Stop> all = new ArrayList<>();
	private final Map<MethodInfo, List<Stop>> known = new HashMap<>();
	private final Recording recording;
	private final Names names;
	final List<String> problems = new ArrayList<>();

	Stops(Path file, Recording recording, Names names) throws IOException {
		this.recording = recording;
		this.names = names;

		for (String line : Files.readAllLines(file)) {
			if (line.startsWith("#")) continue;

			String[] parts = line.split("\t", -1);

			if (parts.length == 6 && KINDS.contains(parts[2]) && !parts[3].isBlank()) {
				all.add(stop(new Row(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5])));
			} else {
				problems.add("this row needs a class, a method, a kind that docs/testing.md names, a reason, a caller or nothing, and the number of the callers:\n  " + line);
			}
		}
	}

	private static Stop stop(Row row) {
		boolean andBelow = row.type.endsWith("+");
		Pattern type = Names.pattern(andBelow ? row.type.substring(0, row.type.length() - 1) : row.type);
		return new Stop(row, type, andBelow, Names.methodPattern(row.method), row.from.isEmpty() ? null : Names.pattern(row.from));
	}

	/** Returns null if the walk goes on from the one method to the other. */
	Stop between(MethodInfo from, MethodInfo to) {
		for (Stop stop : known.computeIfAbsent(to, this::find)) {
			if (stop.from == null || stop.from.matcher(names.of(from)).matches()) return stop;
		}

		return null;
	}

	/** Whether no method of this class can run on a server. */
	boolean isNeverUsed(ClassInfo type) {
		return all.stream().anyMatch(stop -> stop.row.kind.equals("never") && stop.from == null && stop.row.method.equals("*") && isMeant(stop, type));
	}

	private List<Stop> find(MethodInfo method) {
		String name = names.member(method.name);
		return all.stream().filter(stop -> stop.method.matcher(name).matches() && isMeant(stop, method.owner)).toList();
	}

	private boolean isMeant(Stop stop, ClassInfo type) {
		if (!stop.andBelow) return stop.type.matcher(names.of(type.name)).matches();

		return recording.allAbove(type.name).stream().anyMatch(above -> stop.type.matcher(names.of(above.name)).matches());
	}

	List<Stop> all() {
		return all;
	}
}
