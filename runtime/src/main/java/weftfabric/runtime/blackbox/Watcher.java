/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Notices a pass of the server loop that does not end and writes down what the server thread does. Vanilla's own
 * watchdog stops the server instead, so it is often switched off.
 */
final class Watcher implements Runnable {
	static final int FILES_TO_KEEP = 20;

	private static final Logger LOGGER = LoggerFactory.getLogger("weft-fabric");
	private static final DateTimeFormatter FILE_NAME = DateTimeFormatter.ofPattern("'stuck-'yyyy-MM-dd_HH.mm.ss'.txt'");
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");
	private static final long LOOK_EVERY_MILLIS = 100;
	/** After one, two and four times the limit. */
	private static final int REPORTS_PER_PASS = 3;

	private final long limit;
	private final Path folder;

	private Pass watched = Pass.NONE;
	private long[] collectionsBefore;
	private int reports;
	/** Where the watched pass is described, or null. */
	private Path file;

	Watcher(long limitSeconds, Path folder) {
		this.limit = TimeUnit.SECONDS.toNanos(limitSeconds);
		this.folder = folder;
	}

	@Override
	public void run() {
		while (true) {
			try {
				Thread.sleep(LOOK_EVERY_MILLIS);
				look(BlackBox.pass(), System.nanoTime());
			} catch (InterruptedException e) {
				return;
			} catch (IOException | RuntimeException e) {
				LOGGER.warn("The black box could not write its report", e);
			} catch (OutOfMemoryError e) {
				// Go on: a report is needed most when the heap is full. Even a line in the log would need memory now.
			}
		}
	}

	void look(Pass pass, long now) throws IOException {
		if (pass != watched) {
			Pass ended = watched;
			Path endedFile = file;
			watched = pass;
			reports = 0;
			file = null;
			collectionsBefore = StuckReport.collections();
			if (endedFile != null) write(endedFile, "Tick " + ended.tick + " ended after " + seconds((pass == Pass.NONE ? now : pass.start) - ended.start), "");
		}

		long age = now - pass.start;

		if (pass != Pass.NONE && reports < REPORTS_PER_PASS && age >= limit << reports) {
			reports++;
			if (file == null) file = newFile();
			write(file, "Tick " + pass.tick + " has been running for " + seconds(age), StuckReport.describe(pass, collectionsBefore));
		}
	}

	private static void write(Path file, String title, String details) throws IOException {
		String text = LocalDateTime.now().format(TIME) + " " + title + "\n\n" + details;
		Files.writeString(file, text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		LOGGER.warn("{}, see {}", title, file);
	}

	private Path newFile() throws IOException {
		Files.createDirectories(folder);
		List<Path> old;

		try (Stream<Path> files = Files.list(folder)) {
			old = files.filter(path -> path.getFileName().toString().matches("stuck-.*\\.txt")).sorted().toList();
		}

		for (Path path : old.subList(0, Math.max(0, old.size() + 1 - FILES_TO_KEEP))) Files.delete(path);
		return folder.resolve(LocalDateTime.now().format(FILE_NAME));
	}

	private static String seconds(long nanos) {
		return String.format(Locale.ROOT, "%.1f s", nanos / 1e9);
	}
}
