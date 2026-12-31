/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

/** The line the test kit reads when the server is gone. */
final class VerifySummary {
	private VerifySummary() { }

	/** The log is already closed when the JVM ends, and System.out leads to it. */
	static void print(String feature, long compared, long different) {
		new PrintStream(new FileOutputStream(FileDescriptor.out), true, StandardCharsets.UTF_8)
				.printf("[weft-fabric verify] %s: %d compared, %d different%n", feature, compared, different);
	}
}
