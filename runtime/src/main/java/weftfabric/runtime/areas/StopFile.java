/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

/** Tells why one thread does everything. As long as this file is there, that stays so after every start. The owner deletes it. */
final class StopFile {
	private static final Logger LOGGER = LogUtils.getLogger();
	private static final String HEAD = """
			# As long as this file is there, weft-fabric does everything on one thread, because of what is written below.
			# The server works normally that way, only slower. Keep the text for whoever looks for the mistake.
			# Areas run side by side again when this file is deleted and the server has started again.

			""";

	private final Path path;
	/** What could not be written yet. */
	private String open = "";

	StopFile(Path path) {
		this.path = path;
	}

	boolean exists() {
		return Files.exists(path);
	}

	/** Whether there is a place for it. Nobody may find out only after a fault that there is none. */
	boolean canBeMade() {
		try {
			return Files.isWritable(Files.createDirectories(path.getParent()));
		} catch (IOException e) {
			return false;
		}
	}

	/** Returns false if the text has to wait for the next try. */
	synchronized boolean add(String text) {
		open += text;
		return write();
	}

	/** Tries again what did not work before. Any thread may do that, it is one short operation. */
	synchronized boolean write() {
		if (open.isEmpty()) return true;

		try {
			Files.writeString(path, exists() ? open : HEAD + open, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
			open = "";
			return true;
		} catch (IOException e) {
			LOGGER.error("[weft-fabric] {} cannot be written", path, e);
			return false;
		}
	}

	@Override
	public String toString() {
		return path.toString();
	}
}
