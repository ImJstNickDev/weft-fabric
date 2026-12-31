/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DailyCsvTest {
	private static final LocalDate TODAY = LocalDate.of(2026, 3, 1);
	private static final LocalDate YESTERDAY = TODAY.minusDays(1);

	@TempDir
	Path temp;
	private Path folder;
	private DailyCsv csv;

	@BeforeEach
	void create() {
		folder = temp.resolve("new");
		csv = new DailyCsv(folder, 30);
	}

	private void append(LocalDate day, String... namesAndValues) throws IOException {
		Map<String, String> columns = new LinkedHashMap<>();
		for (int i = 0; i < namesAndValues.length; i += 2) columns.put(namesAndValues[i], namesAndValues[i + 1]);
		csv.append(day, columns);
		Files.setLastModifiedTime(folder.resolve("census.csv"), FileTime.from(day.atStartOfDay(ZoneId.systemDefault()).toInstant()));
	}

	private List<String> files() throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			return files.map(path -> path.getFileName().toString()).sorted().toList();
		}
	}

	private List<String> lines(String name) throws IOException {
		return Files.readAllLines(folder.resolve(name));
	}

	@Test
	void theHeaderIsWrittenOnce() throws IOException {
		append(TODAY, "a", "1", "b", "2");
		csv = new DailyCsv(folder, 30); // as after a restart
		append(TODAY, "a", "3", "b", "4");

		assertEquals(List.of("a,b", "1,2", "3,4"), lines("census.csv"));
	}

	@Test
	void everyDayHasItsOwnFile() throws IOException {
		append(YESTERDAY, "a", "1");
		append(TODAY, "a", "2");

		assertEquals(List.of("a", "1"), lines("census-2026-02-28.csv"));
		assertEquals(List.of("a", "2"), lines("census.csv"));
	}

	@Test
	void newColumnsStartANewFile() throws IOException {
		append(TODAY, "a", "1");
		append(TODAY, "b", "2");
		append(TODAY, "c", "3");

		assertEquals(List.of("a", "1"), lines("census-2026-03-01.csv"));
		assertEquals(List.of("b", "2"), lines("census-2026-03-01-2.csv"));
		assertEquals(List.of("c", "3"), lines("census.csv"));
	}

	@Test
	void oldFilesAreDeleted() throws IOException {
		Files.createDirectories(folder);

		for (String name : List.of("census-2026-01-29.csv", "census-2026-01-29-2.csv", "census-2026-01-30.csv", "census-mine.csv", "stuck-2020-01-01.txt")) {
			Files.createFile(folder.resolve(name));
		}

		append(TODAY, "a", "1");

		assertEquals(List.of("census-2026-01-30.csv", "census-mine.csv", "census.csv", "stuck-2020-01-01.txt"), files());
	}
}
