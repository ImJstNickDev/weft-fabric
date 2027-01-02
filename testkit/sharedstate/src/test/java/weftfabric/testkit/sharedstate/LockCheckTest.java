/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LockCheckTest {
	@TempDir
	Path folder;
	private SmallGame game;

	/** Whoever asks for a chunk waits for the others, and the table of the board has a lock. */
	@BeforeEach
	void start() throws IOException, URISyntaxException {
		game = new SmallGame(folder);
		game.readEverything();
		game.treat("Board", "points", "lock");
		game.treat("Player", "CHUNKS", "concurrent");
		game.locks.add("exit\t\t~Level\tchunk\t\tThe others have to stand.\t");
		game.locks.add("lock\tboard\t~Board\tadd, addAndAsk\t\tOne table for all.\t");
	}

	@Test
	void findsWaysOutOfLocksAndForgottenLocks() throws IOException {
		assertEquals(Set.of(
				"the turn can end or wait while this is locked: board\n  Board.addAndAsk\n    > Level.chunk",
				"the turn can end or wait while this is locked: Player.tick\n  Player.lambda$tick$0\n    > Level.chunk",
				"nobody has the lock for Board points\n  Level.tick\n    > Player.tick\n    > Board.get"), Set.copyOf(game.problems()));
	}

	@Test
	void findsALockInsideAnother() throws IOException {
		game.locks.set(0, "lock\tchunks\t~Level\tchunk\t\tOne table for all.\t");

		assertTrue(game.problems().contains("another lock is wanted while this is locked: board\n  Board.addAndAsk\n    > Level.chunk"));
	}

	@Test
	void believesWhatSomebodyHasReadUntilTheCodeChanges() throws IOException {
		game.locks.add("read\tboard\t~Board\taddAndAsk\t~Level.chunk\tThis is only a test.\t?");
		game.locks.add("read\t*\t~Player\tlambda$tick$*\t~Level.chunk\tThis is only a test.\t?");
		game.locks.add("without\t\t~Board\tget\t\tThis is only a test.\t?");

		assertEquals(3, game.problems().size(), "each of the rows needs its number");
		game.readEverything();
		assertEquals(List.of(), game.problems());

		game.classes.computeIfPresent("Board", (name, code) -> CheckTest.changed(code));
		assertTrue(game.problems().stream().anyMatch(problem -> problem.startsWith(
				"somebody has to read this again, the code or its callers have changed:\n  read\tboard\tBoard\taddAndAsk\tLevel.chunk\t")));
	}
}
