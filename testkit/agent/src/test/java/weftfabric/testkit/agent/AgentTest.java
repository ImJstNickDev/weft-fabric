/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import weftfabric.testgame.StartsLate;

/** Runs in a JVM that was started with the agent, see build.gradle. */
class AgentTest {
	private static List<Object> drawFromEverySource() {
		List<Object> drawn = new ArrayList<>();
		List<Integer> shuffled = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9));
		Collections.shuffle(shuffled);
		drawn.addAll(shuffled);
		drawn.add(new Random().nextLong());
		drawn.add(Math.random());
		drawn.add(StrictMath.random());
		drawn.add(ThreadLocalRandom.current().nextInt());
		drawn.add(UUID.randomUUID());
		drawn.add(new SecureRandom().nextLong());
		drawn.add(new SplittableRandom().nextLong());
		drawn.add(RandomGenerator.getDefault().nextLong());
		drawn.add(RandomGenerator.of("Xoroshiro128PlusPlus").nextLong());
		return drawn;
	}

	@Test
	void everySourceFollowsTheSeed() {
		Streams.reset(1);
		List<Object> first = drawFromEverySource();
		Streams.reset(1);
		assertEquals(first, drawFromEverySource());
		Streams.reset(2);
		List<Object> other = drawFromEverySource();

		for (int i = 9; i < first.size(); i++) {
			assertNotEquals(first.get(i), other.get(i));
		}
	}

	@Test
	void otherThreadsDoNotDisturb() throws InterruptedException {
		Streams.reset(1);
		long expected = Streams.nextSeed();
		Streams.reset(1);
		Thread other = new Thread(AgentTest::drawFromEverySource);
		other.start();
		other.join();
		assertEquals(expected, Streams.nextSeed());
		assertEquals(1, Streams.draws());
	}

	@Test
	void aClassThatStartsTakesNothingFromTheTurn() {
		Streams.reset(1);
		long expected = Streams.nextSeed();
		Streams.reset(1);
		StartsLate.roll();
		assertEquals(1, Streams.draws());
		assertEquals(expected, Streams.nextSeed());
	}

	@Test
	void everyUseIsCounted() {
		Streams.reset(1);
		drawFromEverySource();
		long draws = Streams.draws();
		Math.random();
		Collections.shuffle(new ArrayList<>(List.of(1, 2, 3)));
		assertEquals(draws + 2, Streams.draws());
	}

	@Test
	void anIncompleteLedgerIsAnError(@TempDir Path folder) {
		assertThrows(IllegalStateException.class, () -> Ledger.write(folder.resolve("ledger.txt"), Set.of("not.recorded")));
		assertFalse(Files.exists(folder.resolve("ledger.txt")));
	}

	/** As in a late call: the other thread goes on with the numbers of the one that waits, and that one goes on behind them. */
	@Test
	void aWaitingThreadLendsItsNumbers() throws InterruptedException {
		Streams.reset(1);
		Streams.enter(7);
		List<Long> expected = List.of(Streams.nextSeed(), Streams.nextSeed(), Streams.nextSeed());

		Streams.enter(7);
		List<Long> drawn = new ArrayList<>(List.of(Streams.nextSeed()));
		Streams.Stream own = Streams.own();
		List<Long> ofOther = new ArrayList<>();
		Thread other = new Thread(() -> {
			Streams.enter(9);
			ofOther.add(Streams.nextSeed());
			Streams.Stream before = Streams.swap(own);
			drawn.add(Streams.nextSeed());
			Streams.swap(before);
			ofOther.add(Streams.nextSeed());
		});
		other.start();
		other.join();
		drawn.add(Streams.nextSeed());
		assertEquals(expected, drawn);

		Streams.enter(9);
		assertEquals(List.of(Streams.nextSeed(), Streams.nextSeed()), ofOther);
	}

	private record Named(String name) implements StableHash {
	}

	@Test
	void hashesAndOrdersAreTheSameInEveryJvm() {
		assertEquals("java.nio.file.StandardOpenOption".hashCode() * 31 + "SPARSE".hashCode(), StandardOpenOption.SPARSE.hashCode());
		assertEquals("[c, b, a, e, d]", Set.of("a", "b", "c", "d", "e").toString());

		List<String> methods = Arrays.stream(String.class.getMethods()).filter(method -> method.getDeclaringClass() == String.class).map(Method::getName).toList();
		assertEquals(methods.stream().sorted().toList(), methods);

		Set<Named> compared = Collections.newSetFromMap(new IdentityHashMap<>());
		List.of("one", "two", "three", "four", "five", "six").forEach(name -> compared.add(new Named(name)));
		assertEquals("[six, one, four, two, five, three]", compared.stream().map(Named::name).toList().toString());
	}
}
