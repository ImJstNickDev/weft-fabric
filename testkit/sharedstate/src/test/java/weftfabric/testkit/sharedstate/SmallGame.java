/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The classes of {@link Fixture}, checked against tables that a test fills, in the same way as the real server. */
final class SmallGame {
	/** Every class of the fixture has a name that starts like this. The tests leave it out. */
	private static final String START = Fixture.class.getName() + "$";
	private static final Scan.Setup SETUP = new Scan.Setup(Set.of(START + "Level.tick"), Set.of(START + "Creature"), Set.of(START + "Level"));

	/** The code of each class by its name. A test can put other code here. */
	final Map<String, byte[]> classes = new TreeMap<>();
	/** The rows of the three tables, with a tilde for the start of every name. */
	final List<String> fields = new ArrayList<>();
	final List<String> stops = new ArrayList<>();
	final List<String> locks = new ArrayList<>();
	private final Path folder;

	/** @param folder an empty one for the tables */
	SmallGame(Path folder) throws IOException, URISyntaxException {
		this.folder = folder;
		Path compiled = Path.of(Fixture.class.getResource("Fixture.class").toURI()).getParent();

		try (DirectoryStream<Path> files = Files.newDirectoryStream(compiled, "Fixture$*.class")) {
			for (Path file : files) {
				String name = file.getFileName().toString();
				classes.put(name.substring("Fixture$".length(), name.length() - ".class".length()), Files.readAllBytes(file));
			}
		}
	}

	Main.Result check() throws IOException {
		write("fields.tsv", fields);
		write("stops.tsv", stops);
		write("locks.tsv", locks);
		return Main.check(new Recording(classes.values(), Map.of()), Names.read(write("names.tsv", List.of())), folder, SETUP);
	}

	private Path write(String name, List<String> rows) throws IOException {
		return Files.write(folder.resolve(name), rows.stream().map(row -> row.replace("~", START)).toList());
	}

	/** What the command would print, one text for each problem. */
	List<String> problems() throws IOException {
		return check().problems().stream().map(SmallGame::withoutStart).toList();
	}

	static String withoutStart(String text) {
		return text.replace(START, "");
	}

	/** Does what the command asks for: takes over every row that it prints, as if somebody had read the code. */
	void readEverything() throws IOException {
		for (String problem : check().problems()) {
			String row = problem.lines().skip(1).findFirst().orElseThrow().strip();

			if (problem.startsWith("no row for this")) {
				fields.add(row.replace("\t?\t?\t", "\tharmless\tThis is only a test.\t"));
			} else {
				renew(stops, row);
				renew(locks, row);
			}
		}
	}

	/** Only the number at the end is new. */
	private static void renew(List<String> rows, String printed) {
		String same = printed.substring(0, printed.lastIndexOf('\t') + 1);
		rows.replaceAll(row -> row.replace("~", START).startsWith(same) ? printed : row);
	}

	/** Writes another treatment into the row of a field. */
	void treat(String type, String field, String treatment) {
		fields.replaceAll(row -> row.startsWith(START + type + "\t" + field + "\t") ? row.replace("\tharmless\t", "\t" + treatment + "\t") : row);
	}
}
