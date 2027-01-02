/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.BrokenBarrierException;
import java.util.concurrent.CyclicBarrier;
import java.util.function.IntConsumer;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.GameRules;

/** What the engine does for the mods of the server. */
@Timeout(value = 30, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class ModsTest {
	private static final int FAR = 64;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Two areas with two turns each. The first turns of both run at the same time, then the second ones. */
	private static void run(AreaForm form, IntConsumer turn) {
		Here.startGame();
		Land land = new Land();
		land.join(0, 0, null);
		land.join(FAR, 0, null);
		LevelGround ground = new LevelGround(null, land);
		ground.searchAreas();

		new Fork<>(ground, form, new Fork.Loop<Integer>() {
			@Override
			public @Nullable Area areaOf(Integer number) {
				return land.cellAt(number % 2 * FAR, 0).area;
			}

			@Override
			public boolean isUnknown(Integer number) {
				return false;
			}

			@Override
			public Fork.When ask(Integer number, Area area) {
				return Fork.When.BESIDE;
			}

			@Override
			public void turn(Integer number) {
				Here.get().startTurn(number, 0);
				turn.accept(number);
			}
		}, List.of(0, 1, 2, 3)).run();
	}

	private static void meet(CyclicBarrier barrier) {
		try {
			barrier.await();
		} catch (InterruptedException | BrokenBarrierException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void eachAreaHasItsOwnFieldsOfMods() {
		CyclicBarrier both = new CyclicBarrier(2);
		Map<String, Object> texts = ModTables.messageContexts(new HashMap<>(Map.of("outside", 1)));
		Object[] places = new Object[4];

		run(AreaForm.THREADS, number -> {
			boolean isFirst = number % 2 == 0;
			meet(both);
			ModFields.setParsing(isFirst);
			ModFields.setWiresGivePower(isFirst);
			assertNull(texts.put("who", number), "the turn before took it out");
			places[number] = ModFields.randomPos(null);
			meet(both);
			assertEquals(isFirst, ModFields.isParsing());
			assertEquals(isFirst, ModFields.wiresGivePower());
			assertFalse(texts.containsKey("outside"));
			assertEquals(number, texts.remove("who"));
		});

		assertFalse(ModFields.isParsing());
		assertTrue(ModFields.wiresGivePower(), "as the mod starts");
		assertEquals(Map.of("outside", 1), texts);
		assertSame(places[0], places[2]);
		assertNotSame(places[0], places[1]);
	}

	@Test
	void aSpikeSwitchesTheLootOffForItsOwnTurn() {
		GameRules.Key<GameRules.BooleanValue> loot = GameRules.RULE_DOMOBLOOT;
		assertFalse(ModFields.switchLoot(), "outside of a turn the rule itself changes");

		for (AreaForm form : AreaForm.values()) {
			run(form, number -> {
				assertTrue(ModFields.isOn(loot, true), "a turn that broke off leaves nothing behind");
				if (number % 2 == 1) return;

				assertTrue(ModFields.switchLoot());
				assertFalse(ModFields.isOn(loot, true));
				assertTrue(ModFields.isOn(GameRules.RULE_MOBGRIEFING, true));
				assertTrue(ModFields.switchLoot());
				assertTrue(ModFields.isOn(loot, true));
				assertFalse(ModFields.isOn(loot, false), "the owner switched it off");
				ModFields.switchLoot();
			});

			assertTrue(ModFields.isOn(loot, true));
		}
	}

	@Test
	void tablesOfModsLoseNothing() throws InterruptedException {
		for (Map<Integer, Integer> table : List.of(ModTables.locked(new HashMap<Integer, Integer>()), ModTables.locked(new WeakHashMap<Integer, Integer>()),
				ModTables.locked((Map<Integer, Integer>) new HashMap<Integer, Integer>()), ModTables.concurrent(new HashMap<Integer, Integer>()))) {
			List<Integer> kept = new ArrayList<>(); // or the weak table forgets them
			List<Thread> threads = new ArrayList<>();

			for (int first = 0; first < 4; first++) {
				List<Integer> mine = new ArrayList<>();
				for (int i = 0; i < 20_000; i++) mine.add(1000 + i * 4 + first);
				kept.addAll(mine);

				threads.add(new Thread(() -> {
					for (Integer key : mine) {
						table.put(key, key);
						if (key % 8 < 4) table.remove(key);
					}
				}));
			}

			for (Thread thread : threads) thread.start();
			for (Thread thread : threads) thread.join();
			assertEquals(kept.stream().filter(key -> key % 8 >= 4).count(), table.size(), table.getClass().getName());
			for (Integer key : kept) assertEquals(key % 8 < 4 ? null : key, table.get(key));
		}
	}

	@Test
	void asksBeforeEachForkWhetherAllIsQuiet() {
		String[] answers = new String[2];
		QuietCheck check = new QuietCheck(null, List.of(() -> answers[0], () -> answers[1]));
		assertTrue(check.ask(true));
		assertFalse(check.ask(false), "a debug screen");

		answers[1] = "a logger";
		assertFalse(check.ask(true));
		answers[1] = null;
		assertTrue(check.ask(true));

		assertFalse(new QuietCheck("an unknown mod", List.of()).ask(true));
		assertFalse(new QuietCheck(null, List.of(() -> {
			throw new IllegalStateException("changed");
		})).ask(true));
	}

	@Test
	void aModThatIsNotThereIsNotAsked() throws ReflectiveOperationException {
		List<QuietCheck.Watch> watches = new ArrayList<>();
		ModWatches.addTo(watches, mod -> false);
		assertEquals(List.of(), watches);
	}

	@Test
	void namesAModThatNobodyHasRead(@TempDir Path folder) throws IOException {
		Path known = Files.writeString(folder.resolve("known.jar"), "known"), changed = Files.writeString(folder.resolve("changed.jar"), "changed");
		Path accepted = folder.resolve("areas-mods.txt");
		Set<String> list = Set.of(KnownMods.hash(known));
		assertEquals(16, KnownMods.hash(known).length());
		assertNull(KnownMods.findUnknown(List.of(known), list, accepted));

		String line = KnownMods.hash(changed) + " changed.jar";
		String message = KnownMods.findUnknown(List.of(known, changed), list, accepted);
		assertTrue(message.endsWith(accepted + ": " + line), message);

		Files.writeString(accepted, line + "\n");
		assertNull(KnownMods.findUnknown(List.of(known, changed), list, accepted));
	}
}
