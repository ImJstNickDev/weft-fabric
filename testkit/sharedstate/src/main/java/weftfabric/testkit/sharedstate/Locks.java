/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** The file locks.tsv: what only one area at a time may do, and what somebody has read about the code inside. */
final class Locks {
	/** What a row can be. The words are explained in docs/testing.md. */
	static final Set<String> KINDS = Set.of("exit", "lock", "without", "read");
	/** Instead of the name of a lock: for every one. */
	private static final String EVERY = "*";

	/** One row. {@code methods} are names with commas between them, {@code calls} is class and method of what they call. */
	record Row(String kind, String lock, String type, String methods, String calls, String reason, String hash) {
		@Override
		public String toString() {
			return String.join("\t", kind, lock, type, methods, calls, reason, hash);
		}
	}

	/** A row that is ready to be compared. */
	record Rule(Row row, Pattern type, List<Pattern> methods, Pattern calls) {
		boolean isFor(String lock) {
			return row.lock.equals(EVERY) || row.lock.equals(lock);
		}

		boolean isMeant(Names names, MethodInfo method) {
			String name = names.member(method.name);
			return methods.stream().anyMatch(pattern -> pattern.matcher(name).matches()) && type.matcher(names.of(method.owner.name)).matches();
		}

		boolean isMeant(Names names, MethodInfo from, MethodInfo to) {
			return isMeant(names, from) && calls.matcher(names.of(to)).matches();
		}
	}

	private final List<Rule> rules = new ArrayList<>();
	final List<String> problems = new ArrayList<>();

	Locks(Path file) throws IOException {
		for (String line : Files.readAllLines(file)) {
			if (line.startsWith("#")) continue;

			String[] parts = line.split("\t", -1);

			if (parts.length == 7 && KINDS.contains(parts[0]) && !parts[5].isBlank()) {
				rules.add(rule(new Row(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5], parts[6])));
			} else {
				problems.add("this row needs a kind that docs/testing.md names, a lock, a class, methods, a call or nothing, a reason, and a number or nothing:\n  " + line);
			}
		}
	}

	private static Rule rule(Row row) {
		return new Rule(row, Names.pattern(row.type), Arrays.stream(row.methods.split(", ")).map(Names::methodPattern).toList(), Names.pattern(row.calls));
	}

	List<Rule> all(String... kinds) {
		return rules.stream().filter(rule -> List.of(kinds).contains(rule.row.kind)).toList();
	}
}
