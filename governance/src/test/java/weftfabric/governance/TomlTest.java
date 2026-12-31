/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

public class TomlTest {
	@Test
	public void readsEverythingThatRulesUse() {
		String text = """
				# a comment
				[empty]

				[ plain ] # another one
				word-1_b = "a # is no comment here"
				"with.dots#and more" = -5
				none = []
				one = ["x"]
				many = [ # they may span lines
					"x", "y",

					"z",  # and end with a comma
				]
				""";

		assertEquals(Map.of("empty", Map.of(), "plain", Map.of("word-1_b", "a # is no comment here", "with.dots#and more", -5, "none", List.of(), "one", List.of("x"), "many", List.of("x", "y", "z"))), Toml.read(text));
		assertEquals(Toml.read(text), Toml.read(text.replace("\n", "\r\n")));
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '`', value = {
			"1 | a = 1",
			"2 | [t]!a",
			"2 | [t]!a = ",
			"2 | [t]!a = yes",
			"2 | [t]!a = 1 2",
			"2 | [t]!a = 1.5",
			"2 | [t]!a = \"open",
			"2 | [t]!a = \"back\\slash\"",
			"3 | [t]!a = [\"x\"!\"y\"]",
			"3 | [t]!a = [!",
			"3 | [t]!a = 1!a = 2",
			"2 | [t]![t]",
			"1 | [t",
			"1 | [[t]]",
	})
	public void saysWhereAnErrorIs(int line, String text) {
		String message = assertThrows(IllegalArgumentException.class, () -> Toml.read(text.replace('!', '\n'))).getMessage();
		assertEquals("line " + line, message.substring(0, message.indexOf(':')));
	}
}
