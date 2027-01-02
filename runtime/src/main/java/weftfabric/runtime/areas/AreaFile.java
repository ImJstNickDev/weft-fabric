/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Adds up what was counted and writes the report, on a thread of its own. */
final class AreaFile {
	private static final Logger LOGGER = LoggerFactory.getLogger("weft-fabric");

	private final Path file;
	private final ExecutorService thread = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().name("weft-fabric areas").factory());
	/** Since the start. Only the thread uses it. */
	private final Counts total = new Counts();
	/** Without the last minute and the stacks. */
	private volatile List<String> lastReport = List.of("The first minute is not over yet.");

	AreaFile(Path file) {
		this.file = file;
	}

	/** Nobody may change the counts after that. */
	void add(Counts period) {
		thread.execute(() -> report(period));
	}

	private void report(Counts period) {
		if (period.ticks == 0) return;

		total.add(period);
		boolean isWatching = Areas.FORM == null;
		List<String> lines = new ArrayList<>();
		lines.add((isWatching ? "What the engine for areas would meet" : "What the areas did") + ", written on " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd 'at' HH:mm")));
		lines.add("");
		lines.add("SINCE THE START");
		lines.addAll(describe(total));
		lastReport = List.copyOf(lines);

		lines.add("");
		lines.add("THE LAST MINUTE");
		lines.addAll(describe(period));

		if (isWatching) {
			AreaReport sinceStart = new AreaReport(total);
			lines.add("");
			lines.add("HOW IT CAME TO WHAT NO QUESTION HAD ANNOUNCED");
			lines.addAll(sinceStart.stacks(false));
			lines.add("");
			lines.add("HOW TURNS THAT WOULD BE ALONE LEFT THE AREA");
			lines.addAll(sinceStart.stacks(true));
		} else {
			lines.add("");
			lines.addAll(RunReport.state());
		}

		try {
			Files.createDirectories(file.getParent());
			Path unfinished = file.resolveSibling(file.getFileName() + ".tmp");
			Files.write(unfinished, lines);
			Files.move(unfinished, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.warn("Could not write {}", file, e);
		}
	}

	private static List<String> describe(Counts counts) {
		return Areas.FORM == null ? new AreaReport(counts).lines() : new RunReport(counts).lines();
	}

	List<String> lastReport() {
		return lastReport;
	}

	/** Waits until the last report is written. */
	void close() {
		thread.shutdown();

		try {
			thread.awaitTermination(10, TimeUnit.SECONDS);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}
}
