/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Checks the recorded code of a server against the tables in the folder testkit/sharedstate. */
public final class Main {
	private static final int BUFFER = 1 << 20;

	private Main() {
	}

	/** What a whole run finds out. */
	record Result(Scan scan, Table table, List<String> problems) {
	}

	/** Arguments: the recording of the classes, the file with Mojang's names, the folder with the tables. Ends with 1 if something has to be read. */
	public static void main(String[] args) throws IOException {
		Recording recording;

		try (DataInputStream file = new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0])), BUFFER))) {
			recording = Recording.read(file, Set.of("weftfabric/testkit/", "weftfabric/badmods/"));
		}

		Result result = check(recording, Names.read(Path.of(args[1])), Path.of(args[2]), Scan.Setup.GAME);
		result.problems.forEach(problem -> System.out.println(problem + "\n"));
		System.out.println(recording.classes().size() + " classes, " + result.scan.walk.reached().size() + " methods that a turn can run, " + result.scan.findings().size()
				+ " findings, " + result.table.rows().size() + " rows, " + result.problems.size() + " problems");
		if (!result.problems.isEmpty()) System.exit(1);
	}

	static Result check(Recording recording, Names names, Path tables, Scan.Setup setup) throws IOException {
		Table table = new Table(tables.resolve("fields.tsv"));
		Stops stops = new Stops(tables.resolve("stops.tsv"), recording, names);
		Scan scan = new Scan(recording, names, stops, setup, table);
		Check check = new Check(names);
		check.fields(scan, table);
		check.stops(scan, stops);

		List<String> problems = new ArrayList<>(check.problems);
		problems.addAll(new LockCheck(scan, table, new Locks(tables.resolve("locks.tsv"))).problems);
		return new Result(scan, table, problems);
	}
}
