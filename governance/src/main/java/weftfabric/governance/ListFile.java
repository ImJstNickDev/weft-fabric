/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.List;

/**
 * A text file with one entry per line. We add to it and the owner of the server may edit it.
 *
 * @param purpose the comment at the top of a new file
 */
record ListFile(Path path, String purpose) {
	/** Lines with a # in front are comments. */
	static List<String> entries(String text) {
		return text.lines().map(String::trim).filter(line -> !line.isEmpty() && !line.startsWith("#")).toList();
	}

	List<String> entries() throws IOException {
		return entries(text());
	}

	void add(String entry, String reason) throws IOException {
		String before = text();
		String start = before.isEmpty() ? "# " + purpose + '\n' : before.endsWith("\n") ? "" : "\n";
		Files.createDirectories(path.getParent());
		Files.writeString(path, start + "\n# " + LocalDate.now() + ": " + reason + '\n' + entry + '\n', StandardOpenOption.CREATE, StandardOpenOption.APPEND);
	}

	private String text() throws IOException {
		return Files.exists(path) ? Files.readString(path) : "";
	}
}
