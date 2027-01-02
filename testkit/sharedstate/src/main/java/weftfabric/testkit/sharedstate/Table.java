/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The file fields.tsv: what was found out about every field by reading the code. */
final class Table {
	/** What the number of a row stands for: the code that changes the field, and maybe also where the changed objects come from or who calls that code. */
	enum Cover {
		CODE, ORIGIN, CALLERS
	}

	/** {@code member} is a field, a method with brackets, or a star for all fields of the class that have no row of their own. */
	record Row(String type, String member, String treatment, String reason, String date, String hash) {
		/** Whether the field holds an object that never changes, so that its class does not count as shared. */
		boolean isEmpty() {
			return treatment.equals("empty object");
		}

		/** Whether the row says that what is in the field always belongs to one area. */
		boolean isOwn() {
			return treatment.startsWith("own ");
		}

		/** Whether only the search for races in a running server needs the row, because the code of a turn does not change the field itself. */
		boolean isForRaces() {
			return hash.equals(RACES);
		}

		/** What the number of the row has to cover, because the reason would be wrong if it changed. */
		Cover cover() {
			if (isOwn()) return Cover.ORIGIN;

			return ABOUT_CALLERS.contains(treatment) ? Cover.CALLERS : Cover.CODE;
		}

		@Override
		public String toString() {
			return String.join("\t", type, member, treatment, reason, date, hash);
		}
	}

	/** How a field is kept safe, or why it needs nothing. The words are explained in docs/testing.md. */
	static final Set<String> TREATMENTS = Set.of("own entity", "own block entity", "own chunk", "own turn", "own thread", "only at rest", "alone turn", "frozen",
			"note", "context", "per area", "concurrent", "lock", "access", "small fix", "at start", "constant after start", "off", "exit", "quiet", "already safe",
			"harmless", "never", "exception", "empty object");

	/** In place of a number. */
	static final String RACES = "-";

	/** Treatments that say who runs the code, or that nobody does. */
	static final List<String> ABOUT_CALLERS = List.of("alone turn", "only at rest", "exit", "quiet", "never");

	private final Map<String, Row> rows = new LinkedHashMap<>();
	final List<String> problems = new ArrayList<>();

	Table(Path file) throws IOException {
		for (String line : Files.readAllLines(file)) {
			if (line.startsWith("#")) continue;

			String[] parts = line.split("\t", -1);

			if (parts.length != 6 || !TREATMENTS.contains(parts[2]) || parts[3].isBlank()) {
				problems.add("this row needs a class, a field, a treatment that docs/testing.md names, a sentence, a date and the number of the code:\n  " + line);
				continue;
			}

			Row row = new Row(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]);
			if (rows.put(key(row.type, row.member), row) != null) problems.add("two rows for the same field:\n  " + line);
		}
	}

	private static String key(String type, String member) {
		return type + " " + member;
	}

	/** The row of the field itself, or else the one for its whole class. Null if there is none. */
	Row find(String type, String member) {
		Row row = rows.get(key(type, member));
		return row != null || member.endsWith("()") ? row : rows.get(key(type, "*"));
	}

	Collection<Row> rows() {
		return rows.values();
	}
}
