/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;

class ClassFilesTest {
	@Test
	void readsTheClassesOfAJavaThatAsmDoesNotKnow() throws IOException {
		byte[] bytes;

		try (InputStream in = ClassFilesTest.class.getResourceAsStream("ClassFilesTest.class")) {
			bytes = in.readAllBytes();
		}

		bytes[7] = 99;

		assertEquals("weftfabric/governance/ClassFilesTest", new ClassFiles(name -> bytes).find("any").name);
		assertEquals(99, bytes[7]);
	}
}
