/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.watched;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.AbstractObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectIterator;
import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import weftfabric.runtime.areas.SideBySide;

import net.minecraft.SharedConstants;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;

class WatchedEntitiesTest {
	private final WatchedEntities entities = new WatchedEntities();
	private final Int2ObjectOpenHashMap<Thing> all = new Int2ObjectOpenHashMap<>();
	private final Eyes player = new Eyes();

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	/** Something that can be seen. */
	private static final class Thing implements Watched {
		private final Set<ServerPlayerConnection> seenBy = new ReferenceOpenHashSet<>();
		private int x;
		private int z;
		private int range = 80;
		private long chunk;

		@Override
		public Entity weft$entity() {
			throw new AssertionError("only asked when a difference is described");
		}

		@Override
		public Set<ServerPlayerConnection> weft$seenBy() {
			return seenBy;
		}

		@Override
		public int weft$range() {
			return range;
		}

		@Override
		public long weft$chunk() {
			return chunk;
		}

		@Override
		public void weft$setChunk(long chunk) {
			this.chunk = chunk;
		}

		long place() {
			return ChunkPos.asLong(x >> 4, z >> 4);
		}
	}

	/** Somebody who can see 3 chunks far and has all chunks but those with an even sum of x and z that are 3 chunks away. */
	private static final class Eyes implements Viewer, ServerPlayerConnection {
		private int x;
		private int z;

		@Override
		public ServerPlayer getPlayer() {
			throw new AssertionError();
		}

		@Override
		public void send(Packet<?> packet) {
			throw new AssertionError();
		}

		@Override
		public Object key() {
			return this;
		}

		@Override
		public int chunkX() {
			return x >> 4;
		}

		@Override
		public int chunkZ() {
			return z >> 4;
		}

		@Override
		public int distance() {
			return 3;
		}

		@Override
		public boolean hasChunk(int x, int z) {
			int far = Math.max(Math.abs(x - chunkX()), Math.abs(z - chunkZ()));
			return far < 3 || far == 3 && (x + z) % 2 != 0;
		}

		@Override
		public boolean sees(Watched watched) {
			return watched.weft$seenBy().contains(this);
		}

		@Override
		public boolean shouldSee(Watched watched) {
			Thing thing = (Thing) watched;
			int range = Math.min(thing.range, 48);
			return (x - thing.x) * (x - thing.x) + (z - thing.z) * (z - thing.z) <= range * range;
		}
	}

	private Thing put(int id, int x, int z) {
		Thing thing = new Thing();
		thing.x = x;
		thing.z = z;
		all.put(id, thing);
		entities.add(thing, thing.place());
		return thing;
	}

	/** What the game does with one entity. */
	private boolean ask(Thing thing) {
		boolean shouldSee = player.hasChunk(thing.x >> 4, thing.z >> 4) && player.shouldSee(thing);
		boolean isChange = shouldSee ? thing.seenBy.add(player) : thing.seenBy.remove(player);
		if (isChange) entities.noteChange(thing, player, shouldSee);
		return isChange;
	}

	private List<Object> choose() {
		return new ArrayList<>(entities.findChanges(player, all.values()));
	}

	@Test
	void findsWhatAppearsAndWhatDisappears() {
		Thing near = put(1, 10, 10);
		Thing far = put(2, 60, 10);
		assertEquals(List.of(near), choose());
		ask(near);
		assertEquals(List.of(), choose());

		player.x = 40;
		assertEquals(List.of(far), choose());
		ask(far);
		player.x = 59;
		assertEquals(List.of(near), choose());
	}

	@Test
	void findsWhatIsLeftBehindByATeleport() {
		Thing here = put(1, 10, 10);
		ask(here);
		player.x = 5000;
		assertEquals(List.of(here), choose());
		ask(here);
		assertEquals(List.of(), choose());
	}

	@Test
	void repairsAWrongCount() {
		Thing here = put(1, 10, 10);
		ask(here);
		entities.noteChange(here, player, true);
		assertEquals(List.of(), choose());
		player.x = 5000;
		assertEquals(List.of(here), choose());
	}

	@Test
	void forgetsWhatIsRemoved() {
		Thing first = put(1, 10, 10);
		Thing second = put(2, 11, 10);
		ask(first);
		ask(second);
		all.remove(1);
		entities.remove(first);
		player.x = 5000;
		assertEquals(List.of(second), choose());
	}

	@Test
	void noticesWhatTheGameChangesInstead() {
		Thing first = put(1, 10, 10);
		Thing second = put(2, 11, 10);
		entities.startNoting(entities.findChanges(player, all.values()));
		ask(first);
		ask(second);
		assertTrue(entities.isAsExpected());

		second.range = 0;
		entities.startNoting(entities.findChanges(player, all.values()));
		assertEquals(false, entities.isAsExpected());
	}

	/** The point of it all: the game has to go through everything only when something is left behind far away. */
	@Test
	void asksAllOnlyWhenSomethingIsFarAway() {
		ObjectCollection<?> nobody = new AbstractObjectCollection<>() {
			@Override
			public ObjectIterator<Object> iterator() {
				throw new AssertionError("goes through everything");
			}

			@Override
			public int size() {
				return all.size();
			}
		};
		put(1, 5000, 0);
		Thing first = put(2, 20, 0);
		Thing second = put(3, 21, 0);
		Thing third = put(4, 50, 0);
		expectAndAsk(nobody, first, second);
		player.x = 68;
		expectAndAsk(nobody, third);
		player.x = 69; // a step too far for the first
		expectAndAsk(nobody, first);
		player.x = 80; // the chunk of the second is now one behind those that can be seen
		expectAndAsk(nobody, second);
		expectAndAsk(nobody);

		all.remove(4);
		entities.remove(third);
		expectAndAsk(nobody);
		player.x = 20;
		expectAndAsk(nobody, first, second);
	}

	private void expectAndAsk(ObjectCollection<?> everything, Thing... changes) {
		assertEquals(Set.of(changes), Set.copyOf(entities.findChanges(player, everything)));
		for (Thing thing : changes) ask(thing);
	}

	/** Moves, adds and removes things and the player at random. The answer has to be that of the loop of the game. */
	@Test
	void findsTheSameAsTheLoopOverAll() {
		Random random = new Random(7);
		int next = 1;

		for (int round = 0; round < 20_000; round++) {
			int action = random.nextInt(20);

			if (action < 2 || all.size() < 60) {
				put(next++, random.nextInt(300), random.nextInt(300)).range = random.nextInt(5) * 20;
			} else if (action < 3) {
				Thing gone = all.remove((int) random(all.keySet().toIntArray(), random));
				entities.remove(gone);
			} else {
				Thing moved = all.get((int) random(all.keySet().toIntArray(), random));
				moved.x += random.nextInt(31) - 15;
				moved.z += random.nextInt(31) - 15;
				entities.move(moved, moved.place());
			}

			player.x = Math.floorMod(player.x + random.nextInt(9) - 4, 300);
			player.z = random.nextInt(200) == 0 ? random.nextInt(300) : player.z;
			List<Object> chosen = choose();
			Set<Object> changed = new ReferenceOpenHashSet<>(all.values());
			changed.removeIf(thing -> !ask((Thing) thing));
			assertEquals(changed, new ReferenceOpenHashSet<>(chosen), "round " + round);
			assertEquals(changed.size(), chosen.size(), "round " + round);
		}
	}

	private static int random(int[] values, Random random) {
		return values[random.nextInt(values.length)];
	}

	@Test
	@Timeout(value = 20, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
	void areasOnSeveralThreadsLeaveTheSameBehind() {
		for (int seed = 0; seed < 5; seed++) {
			List<Object> expected = new WatchedEntitiesTest().play(seed, false);
			assertEquals(expected, new WatchedEntitiesTest().play(seed, true));
			assertTrue(expected.size() > 1000, "not much has happened");
		}
	}

	/** Things come, walk and go in their areas, and a player looks at one of them after each round. Returns the places of what he was told to look at. */
	private List<Object> play(int seed, boolean onThreads) {
		int areas = 4, width = SideBySide.CHUNKS_APART * 16;
		SideBySide level = new SideBySide(areas, onThreads);
		List<Random> luck = new ArrayList<>();
		List<List<Thing>> things = new ArrayList<>();

		for (int area = 0; area < areas; area++) {
			luck.add(new Random(seed * 10 + area));
			things.add(new ArrayList<>());
		}

		List<Object> ret = new ArrayList<>();

		for (int tick = 0; tick < 200; tick++) {
			List<List<Runnable>> turns = new ArrayList<>();

			for (int area = 0; area < areas; area++) {
				int from = area * width;
				Random random = luck.get(area);
				List<Thing> own = things.get(area);
				turns.add(Collections.nCopies(50, () -> changeOne(own, random, from)));
			}

			level.run(turns);
			all.clear();
			things.forEach(own -> own.forEach(thing -> all.put(all.size(), thing)));
			player.x = tick % areas * width + tick % 90;
			List<Watched> chosen = entities.findChanges(player, all.values());
			Set<Object> changed = new ReferenceOpenHashSet<>();

			for (Thing thing : all.values()) {
				assertEquals(thing.place(), thing.chunk);
				if (ask(thing)) changed.add(thing);
			}

			assertEquals(changed, new ReferenceOpenHashSet<Object>(chosen));
			for (Watched watched : chosen) ret.add(watched.weft$chunk());
		}

		return ret;
	}

	private void changeOne(List<Thing> own, Random random, int from) {
		if (own.size() < 30 || random.nextInt(10) == 0) {
			Thing thing = new Thing();
			thing.x = from + random.nextInt(100);
			thing.z = random.nextInt(100) - 50;
			own.add(thing);
			entities.add(thing, thing.place());
			if (random.nextBoolean() && thing.seenBy.add(player)) entities.noteChange(thing, player, true);
			return;
		}

		Thing thing = own.get(random.nextInt(own.size()));

		if (random.nextInt(10) == 0) {
			own.remove(thing);
			entities.remove(thing);
		} else {
			thing.x = from + random.nextInt(100);
			entities.move(thing, thing.place());
		}
	}
}
