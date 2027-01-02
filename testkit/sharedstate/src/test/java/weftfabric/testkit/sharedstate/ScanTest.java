/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.TreeSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ScanTest {
	/** Two types that are not in the recording. */
	interface EntryPoint {
		void start();
	}

	static final class Absent {
		static void start() {
		}
	}

	@TempDir
	Path folder;
	private SmallGame game;

	@BeforeEach
	void start() throws IOException, URISyntaxException {
		game = new SmallGame(folder);
	}

	private Collection<Finding> findings() throws IOException {
		return game.check().scan().findings();
	}

	@Test
	void findsEveryHiddenChangeAndNothingElse() throws IOException {
		TreeSet<String> found = new TreeSet<>();
		for (Finding finding : findings()) found.add(SmallGame.withoutStart(finding.toString()));

		assertEquals(new TreeSet<>(List.of(
				"AnswerOfLambda HIDDEN", "AnswerOfLambda WAY",
				"ArrayInStaticField SCRATCH",
				"AsksForThread tick()",
				"Board points",
				"Box width",
				"CountDown asked",
				"CountingGoal started",
				"FieldOfALibrary PLACE",
				"FirstValue next",
				"InsideOptional NOTES",
				"Key hashed",
				"Lambda runs",
				"LambdaThatRemembers counter()",
				"Level changes", "Level numbers",
				"ListFromElsewhere PAGES",
				"ListOfItsOwnKind NAMES",
				"MapInMap TABLE",
				"MethodReference SEEN",
				"MixinHandler last",
				"Mod heard",
				"OldestEntry CACHE", "OldestEntry thrownOut",
				"OnlyLooks FORGETS",
				"Order compared",
				"Player CHUNKS",
				"Reflection tick()",
				"StaticField total",
				"Tool uses",
				"UnknownFunction tick()",
				"UsesAbsentClass tick()")), found);
	}

	@Test
	void tellsOneWayFromTheTurn() throws IOException {
		Finding runs = findings().stream().filter(finding -> finding.member.equals("runs")).findFirst().orElseThrow();
		List<String> way = runs.path.stream().map(method -> method.owner.name.replaceFirst(".*\\$", "") + "." + method.name).toList();

		assertEquals(List.of("Level.tick", "Lambda.tick", "Lambda.lambda$tick$0"), way);
	}

	@Test
	void endsWhereSomebodyHasDecidedIt() throws IOException {
		game.stops.add("~CountingGoal\tstart\tnever\tThis is only a test.\t\t-");

		assertEquals(0, findings().stream().filter(finding -> finding.member.equals("started")).count());
	}
}
