/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class GuardTest {
	@TempDir
	private Path server;
	private Path file;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void start() {
		file = server.resolve("config/weft-fabric/areas-stopped.txt");
		Guard.start(file);
		assertFalse(Guard.isStopped());
		assertNull(Guard.reason());
	}

	/** Other tests let areas run. */
	@AfterEach
	void forget() throws IOException {
		Files.deleteIfExists(file);
		Guard.start(file);
	}

	@Test
	void aSurpriseTurnsTheAreasOffUntilTheOwnerDeletesTheFile() throws IOException {
		Guard.report(Crossing.Kind.FAULT_A, () -> "a cow runs a command", null);
		assertTrue(Guard.isStopped());
		assertFalse(Guard.mayBeDamaged());
		assertEquals("a cow runs a command", Guard.reason());
		assertEquals(1, Guard.surprises());
		assertEquals(0, Guard.damages());

		String text = Files.readString(file);
		assertTrue(text.startsWith("#"), text);
		assertTrue(text.contains("Fault A: a cow runs a command\n    at "), text);
		assertTrue(text.contains(GuardTest.class.getName()), "it tells where: " + text);

		Guard.start(file); // the next start of the server
		assertTrue(Guard.isStopped());
		assertFalse(Guard.mayBeDamaged(), "a server that has just started does not stop again");
		assertFalse(Guard.takeNews());
		assertTrue(Guard.reason().contains(file.toString()), Guard.reason());

		Files.delete(file);
		Guard.start(file);
		assertFalse(Guard.isStopped());
	}

	@Test
	void everyFaultIsToldOnce() {
		assertFalse(Guard.takeNews());
		Guard.report(Crossing.Kind.FAULT_A, () -> "first", null);
		Guard.report(Crossing.Kind.FAULT_B, () -> "second", new IllegalStateException("because"));
		assertTrue(Guard.takeNews());
		assertFalse(Guard.takeNews());
		assertTrue(Guard.mayBeDamaged());
		assertEquals("first", Guard.reason());
	}

	/** Somebody in the middle of a turn calls it. An exception there could double an item. */
	@Test
	void itNeverThrows() throws IOException {
		Guard.report(Crossing.Kind.FAULT_B, () -> {
			throw new IllegalStateException("broken");
		}, null);
		assertTrue(Guard.mayBeDamaged());
		assertTrue(Files.readString(file).contains("cannot be described because of java.lang.IllegalStateException: broken"));

		Guard.report(Crossing.Kind.FAULT_B, () -> recurse(1), null);
		assertTrue(Files.readString(file).contains("StackOverflowError"));
	}

	private static String recurse(int depth) {
		return depth + recurse(depth + 1);
	}

	@Test
	void whatCannotBeWrittenIsWrittenLater() throws IOException {
		Files.delete(file.getParent());
		Guard.report(Crossing.Kind.FAULT_A, () -> "a cow runs a command", null);
		assertTrue(Guard.isStopped());
		assertFalse(Guard.finishFile());

		Files.createDirectory(file.getParent());
		assertTrue(Guard.finishFile());
		Guard.addToFile("more\n");
		String text = Files.readString(file);
		assertEquals(1, text.split("a cow runs a command", -1).length - 1, text);
		assertTrue(text.startsWith("#") && text.endsWith(" more\n"), text);
	}

	@Test
	void areasStayOffIfThereIsNoPlaceForTheFile() throws IOException {
		Path notAFolder = Files.createFile(server.resolve("full"));
		Guard.start(notAFolder.resolve("areas-stopped.txt"));
		assertTrue(Guard.isStopped());
		assertFalse(Guard.mayBeDamaged());
	}

	@Test
	void manyThreadsCanReportAtOnce() throws Exception {
		List<Thread> threads = new ArrayList<>();

		for (int i = 0; i < 8; i++) {
			Crossing.Kind kind = i % 2 == 0 ? Crossing.Kind.FAULT_A : Crossing.Kind.FAULT_B;
			String what = "turn " + i + " ";
			threads.add(Thread.ofPlatform().start(() -> {
				for (int times = 0; times < 100; times++) Guard.report(kind, () -> what + "x".repeat(2000), null);
			}));
		}

		for (Thread thread : threads) thread.join();
		assertEquals(400, Guard.surprises());
		assertEquals(400, Guard.damages());

		List<String> faults = Files.readAllLines(file).stream().filter(line -> line.contains(" Fault ")).toList();
		assertEquals(100, faults.size(), "no more than that with a stack");
		for (String line : faults) assertTrue(line.matches("\\S+ Fault [AB]: turn \\d x{2000}"), line);
	}

	@Test
	void theFirstReasonStays() {
		Guard.turnOff("somebody wanted it");
		assertTrue(Guard.isStopped());
		assertFalse(Guard.takeNews(), "nobody has to be told");
		assertTrue(Files.notExists(file));
		Guard.report(Crossing.Kind.FAULT_A, () -> "a cow runs a command", null);
		assertEquals("somebody wanted it", Guard.reason());
	}
}
