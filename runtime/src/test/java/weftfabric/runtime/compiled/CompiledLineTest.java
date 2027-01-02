/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.compiled;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import weftfabric.runtime.Verify;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;

class CompiledLineTest {
	private static final List<String> LINES = List.of(
			"log one",
			"scoreboard players add #n x 1",
			"scoreboard players add @s x 1",
			"scoreboard players remove #n x 2",
			"scoreboard players reset #n",
			"scoreboard players set @s[scores={x=3..}] x 0",
			"scoreboard players add @s[tag=a] x 1",
			"scoreboard players add #n missing 1",
			"execute if score #n x matches 1..3 run log low",
			"execute unless score #n x matches ..2 run scoreboard players set #n x 0",
			"execute if score #n missing matches 1 run log never",
			"execute unless score #n missing matches 1 run log never",
			"execute unless score @s x matches 5.. as @a run scoreboard players add @s x 1",
			"execute if score @s x matches 2.. run scoreboard players add @s[tag=a] x 1",
			"execute if score #n x matches 2",
			"execute if data storage pack:storage options{on:1} run log on",
			"execute unless data storage pack:storage options{on:1} if score #n x matches 1 run log off",
			"execute if data storage pack:storage options{on:1} run data modify storage pack:storage options.on set value 0",
			"execute if data storage pack:storage options.on run log known",
			"execute if data storage pack:storage options{on:1b} run log never",
			"execute unless data storage pack:storage options{on:1,off:1} run log half",
			"execute unless data storage pack:storage options.on{on:1} run log other",
			"execute unless data storage pack:missing options{on:1} run log missing",
			"data modify storage pack:storage options.on set value 1",
			"data remove storage pack:storage options.on",
			"data modify storage pack:storage options set value 1",
			"data modify storage pack:storage options set value {on:1,off:1}",
			"tag @s add a",
			"tag @s remove a",
			"execute as @s[scores={x=2..}] run log two",
			"execute if entity @s[tag=a] run call two",
			"execute as @a if entity @s[tag=a] run call three",
			"execute if entity @a[tag=a] run log somebody",
			"call two",
			"call three",
			"execute if entity @s[tag=!a] run nest three",
			"nest two",
			"advancement revoke @s only pack:middle",
			"advancement revoke @s through pack:middle",
			"execute store success score #n x run advancement revoke @s through pack:leaf",
			"advancement revoke @s through pack:alone",
			"execute as @a run advancement revoke @s only pack:root",
			"return 3",
			"return fail",
			"execute if score #n x matches 2 run return 1",
			"execute unless entity @s[tag=a] run return run call three",
			"execute store result score #stored x run call three",
			"execute if entity @s store success score #n x run scoreboard players add @s[tag=a] x 1"
	);

	@TempDir
	static Path folder;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Runs three functions that call each other, and returns everything that can be seen of it. */
	private static List<String> run(int seed, Map<String, List<String>> functions, int commandLimit, int forkLimit, boolean compiled, @Nullable Verify verify) {
		SmallGame game = new SmallGame(folder, seed % 2 == 0);
		functions.forEach(game::addFunction);
		game.store("on", 1);
		if (seed % 3 == 0) game.grant(SmallGame.ADVANCEMENTS.get(seed / 3 % 4));
		if (compiled) game.compile(verify);

		for (int i = 0; i < 3; i++) {
			int left = game.run("one", commandLimit, forkLimit);
			game.log.add(left + " left: " + game.state());
		}

		return game.log;
	}

	private static void compareRandomFunctions(@Nullable Verify verify) {
		for (int seed = 0; seed < 3000; seed++) {
			Random random = new Random(seed);
			Map<String, List<String>> functions = new HashMap<>();

			for (String name : List.of("one", "two", "three")) {
				List<String> lines = new ArrayList<>();
				for (int i = random.nextInt(8); i >= 0; i--) lines.add(LINES.get(random.nextInt(LINES.size())));
				functions.put(name, lines);
			}

			int commandLimit = 1 + random.nextInt(random.nextBoolean() ? 30 : 300);
			int forkLimit = random.nextInt(4) == 0 ? random.nextInt(5) : 1000;
			String context = "seed " + seed + ", at most " + commandLimit + " commands and " + forkLimit + " sources: " + functions;
			assertEquals(String.join("\n", run(seed, functions, commandLimit, forkLimit, false, null)), String.join("\n", run(seed, functions, commandLimit, forkLimit, true, verify)), context);
		}
	}

	@Test
	void functionsDoTheSameAsInTheGame() {
		compareRandomFunctions(null);
	}

	@Test
	void verifyModeFindsNoDifference() {
		Verify verify = Verify.of("compiled-functions in a test");
		compareRandomFunctions(verify);
		assertTrue(verify.toString().endsWith(" 0 different"), verify::toString);
		assertFalse(verify.toString().contains(": 0 compared"), verify::toString);
	}

	/** Otherwise all tests would pass although nothing is answered directly any more, for example after a change of the game. */
	@Test
	void knowsTheUsualLines() {
		String storage = "execute if data storage pack:storage options{on:1}";
		assertEquals(1, questions(storage + " as @e[type=marker,tag=a] at @s run say hi"));
		assertEquals(2, questions("execute unless score 2tick x matches 1 unless entity @s[tag=a] run function pack:one"));
		assertEquals(3, questions(storage + " as @s[scores={x=1..}] if entity @n[distance=..7] run scoreboard players enable @s x"));
		assertEquals(0, questions("scoreboard players add @s x 1"));
	}

	@Test
	void leavesTheRestToTheGame() {
		for (String line : List.of("function pack:one", "return 1", "return run say hi", "execute as @a run say hi", "execute at @s if entity @s run say hi", "execute if block ~ ~ ~ stone run say hi",
				"execute if entity @s if function pack:one run say hi")) {
			assertNull(SmallGame.compile(line), line);
		}
	}

	private static int questions(String line) {
		CompiledLine compiled = SmallGame.compile(line);
		assertNotNull(compiled, line);
		int quota = 0;
		while (!compiled.isWithin(quota)) quota++;
		return quota - 1;
	}
}
