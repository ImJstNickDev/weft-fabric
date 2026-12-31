/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** The line the test kit reads when the server is gone. */
final class VerifySummary {
	private VerifySummary() { }

	/** The log is already closed when the JVM ends, and System.out leads to it. Written at once, because others end at the same time. */
	static void print(String feature, long compared, long different) {
		String line = "[weft-fabric verify] " + feature + ": " + compared + " compared, " + different + " different\n";

		try {
			new FileOutputStream(FileDescriptor.out).write(line.getBytes(StandardCharsets.UTF_8));
		} catch (IOException e) {
			e.printStackTrace();
		}
	}
}
