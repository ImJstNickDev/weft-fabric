/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public class ListFileTest {
	@TempDir
	Path folder;

	@Test
	public void addsToWhatIsThere() throws IOException {
		ListFile file = new ListFile(folder.resolve("config/list.txt"), "What it is for.");
		assertEquals(List.of(), file.entries());

		file.add("one", "first reason");
		assertTrue(Files.readString(file.path()).startsWith("# What it is for.\n\n# "));
		Files.writeString(file.path(), "# by hand\n  two ");
		file.add("three", "second reason");
		assertEquals(List.of("two", "three"), file.entries());
		assertTrue(Files.readString(file.path()).startsWith("# by hand\n  two \n\n# "));
	}
}
