/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.blackbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WatcherTest {
	@TempDir
	Path folder;
	private Watcher watcher;

	@BeforeEach
	void create() {
		watcher = new Watcher(5, folder);
	}

	private void look(Pass pass, double seconds) throws IOException {
		watcher.look(pass, pass.start + (long) (seconds * TimeUnit.SECONDS.toNanos(1)));
	}

	private List<Path> files() throws IOException {
		try (Stream<Path> files = Files.list(folder)) {
			return files.sorted().toList();
		}
	}

	private String report() throws IOException {
		assertEquals(1, files().size());
		return Files.readString(files().getFirst());
	}

	@Test
	void aNormalPassLeavesNothing() throws IOException {
		for (int tick = 0; tick < 100; tick++) look(new Pass(tick), 4.9);
		look(Pass.NONE, 100);

		assertEquals(List.of(), files());
	}

	@Test
	void aStuckPassIsDescribedThreeTimes() throws IOException {
		Pass pass = new Pass(1234);
		pass.enters("entities", null);
		for (int tenths = 0; tenths < 600; tenths++) look(pass, tenths / 10.0);
		look(new Pass(1235), 0);

		String report = report();
		assertEquals(3, report.split("Tick 1234 has been running for", -1).length - 1, report);
		assertTrue(report.contains("running for 5.0 s"));
		assertTrue(report.contains("running for 10.0 s"));
		assertTrue(report.contains("running for 20.0 s"));
		assertEquals(3, report.split("entities\n", -1).length - 1);
		assertTrue(report.contains("\"" + Thread.currentThread().getName() + "\" #"));
		assertTrue(report.contains(getClass().getName()), "the stack of the stuck thread");
		assertEquals(1, report.split("Tick 1234 ended after", -1).length - 1);
	}

	@Test
	void theServerMayStopInsteadOfTicking() throws IOException {
		Pass pass = new Pass(7);
		look(pass, 5);
		watcher.look(Pass.NONE, pass.start + TimeUnit.SECONDS.toNanos(8));

		assertTrue(report().contains("Tick 7 ended after 8.0 s"));
	}

	@Test
	void aReportThatFailedIsTriedAgainLater() throws IOException {
		Path blocked = Files.createFile(folder.resolve("blocked"));
		watcher = new Watcher(5, blocked);
		Pass pass = new Pass(1);
		assertThrows(IOException.class, () -> look(pass, 5));
		look(pass, 9);
		Files.delete(blocked);
		look(pass, 10);
		look(new Pass(2), 0);

		folder = blocked;
		assertTrue(report().contains("Tick 1 has been running for 10.0 s"));
		assertTrue(report().contains("Tick 1 ended after"));
	}

	@Test
	void onlyTheLatestFilesAreKept() throws IOException {
		for (int day = 10; day < 40; day++) Files.createFile(folder.resolve("stuck-2020-01-" + day + "_00.00.00.txt"));
		Path other = Files.createFile(folder.resolve("census.csv"));
		look(new Pass(1), 6);

		assertEquals(Watcher.FILES_TO_KEEP + 1, files().size());
		assertTrue(Files.exists(other));
		assertTrue(Files.exists(folder.resolve("stuck-2020-01-39_00.00.00.txt")));
		assertFalse(Files.exists(folder.resolve("stuck-2020-01-20_00.00.00.txt")));
	}
}
