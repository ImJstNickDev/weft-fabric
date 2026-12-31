/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.census;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A CSV file with one line per measurement. {@code census.csv} is the file of today. When a day is over, or the columns
 * change, it becomes {@code census-<day>.csv}, and files of days long ago are deleted.
 */
final class DailyCsv {
	private static final Pattern OLD_FILE = Pattern.compile("census-(\\d{4}-\\d{2}-\\d{2})(-\\d+)?\\.csv");

	private final Path folder;
	private final Path current;
	private final int daysToKeep;

	DailyCsv(Path folder, int daysToKeep) {
		this.folder = folder;
		this.current = folder.resolve("census.csv");
		this.daysToKeep = daysToKeep;
	}

	synchronized void append(LocalDate today, Map<String, String> columns) throws IOException {
		String header = String.join(",", columns.keySet());

		if (Files.exists(current) && !(lastDay().equals(today) && header.equals(firstLine()))) {
			Files.move(current, unusedName(lastDay()));
		}

		if (Files.notExists(current)) {
			Files.createDirectories(folder);
			Files.writeString(current, header + "\n");
			deleteBefore(today.minusDays(daysToKeep));
		}

		Files.writeString(current, String.join(",", columns.values()) + "\n", StandardOpenOption.APPEND);
	}

	private LocalDate lastDay() throws IOException {
		return LocalDate.ofInstant(Files.getLastModifiedTime(current).toInstant(), ZoneId.systemDefault());
	}

	private String firstLine() throws IOException {
		try (var reader = Files.newBufferedReader(current)) {
			return reader.readLine();
		}
	}

	private Path unusedName(LocalDate day) {
		Path name = folder.resolve("census-" + day + ".csv");
		for (int number = 2; Files.exists(name); number++) name = folder.resolve("census-" + day + "-" + number + ".csv");
		return name;
	}

	private void deleteBefore(LocalDate day) throws IOException {
		try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "census-*.csv")) {
			for (Path file : files) {
				Matcher name = OLD_FILE.matcher(file.getFileName().toString());
				if (name.matches() && name.group(1).compareTo(day.toString()) < 0) Files.delete(file);
			}
		}
	}
}
