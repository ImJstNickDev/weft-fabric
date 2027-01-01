/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.playerdistance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Random;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import net.minecraft.SharedConstants;
import net.minecraft.core.SectionPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.ThrottlingChunkTaskDispatcher;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.TicketStorage;

/** The chunks that get a ticket, with the distances of the game and with ours, in the class of the game that hands them out. */
class PlayerTicketsTest {
	private static final int VIEW = 6;
	private static final int WHOLE_VIEW = 13 * 13;

	private final World original = World.create(false), ours = World.create(true);
	private final List<ChunkPos> players = new ArrayList<>();
	private int view;

	@BeforeAll
	static void startGame() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	PlayerTicketsTest() {
		see(VIEW);
	}

	/** Remembers in which order the chunks got a ticket because of a player. */
	private static final class Tickets extends TicketStorage {
		private final LongOpenHashSet chunks = new LongOpenHashSet();
		private final LongArrayList order = new LongArrayList();

		@Override
		public boolean addTicket(long chunk, Ticket ticket) {
			if (ticket.getType() == TicketType.PLAYER_LOADING && chunks.add(chunk)) order.add(chunk);
			return super.addTicket(chunk, ticket);
		}

		@Override
		public boolean removeTicket(long chunk, Ticket ticket) {
			if (ticket.getType() == TicketType.PLAYER_LOADING) chunks.remove(chunk);
			return super.removeTicket(chunk, ticket);
		}
	}

	/** A level without land. The thread of the queue and the server thread work when the test wants it, so the first can be late. */
	private static final class World extends DistanceManager {
		private static final Class<?> TRACKER = inside("PlayerTicketTracker"), LEVELS = inside("FixedPlayerDistanceChunkTracker");

		private final Queue<Runnable> queueThread, serverThread;
		private final Tickets tickets;
		private final Object tracker = read(DistanceManager.class, this, "playerTicketManager");
		private final ThrottlingChunkTaskDispatcher queue = read(DistanceManager.class, this, "ticketDispatcher");
		private final LongSet loading = read(DistanceManager.class, this, "ticketsToRelease");
		private final PlayerDistances distances;
		private boolean isUpdating;

		private World(Tickets tickets, Queue<Runnable> queueThread, Queue<Runnable> serverThread, PlayerDistances distances) {
			super(tickets, queueThread::add, serverThread::add);
			this.tickets = tickets;
			this.queueThread = queueThread;
			this.serverThread = serverThread;
			this.distances = distances;
			if (distances != null) write(TRACKER, tracker, "queueLevels", new QueuedDistances());
		}

		/** In the game this is a hook in the method that compares. */
		private final class QueuedDistances extends Long2IntOpenHashMap {
			private QueuedDistances() {
				defaultReturnValue(PlayerDistances.FAR);
			}

			@Override
			public int get(long chunk) {
				return isUpdating ? distances.before(chunk, super.get(chunk)) : super.get(chunk);
			}
		}

		static World create(boolean isOurs) {
			return new World(new Tickets(), new ArrayDeque<>(), new ArrayDeque<>(), isOurs ? new PlayerDistances() : null);
		}

		private static Class<?> inside(String name) {
			try {
				return Class.forName(DistanceManager.class.getName() + "$" + name);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}

		@SuppressWarnings("unchecked")
		private static <T> T read(Class<?> owner, Object object, String name) {
			try {
				Field field = owner.getDeclaredField(name);
				field.setAccessible(true);
				return (T) field.get(object);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}

		private static void write(Class<?> owner, Object object, String name, Object value) {
			try {
				Field field = owner.getDeclaredField(name);
				field.setAccessible(true);
				field.set(object, value);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}

		private Object call(Class<?> owner, String name, Class<?>[] types, Object... arguments) {
			try {
				Method method = owner.getDeclaredMethod(name, types);
				method.setAccessible(true);
				return method.invoke(tracker, arguments);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}
		}

		private int level(long chunk) {
			return (int) call(LEVELS, "getLevel", new Class<?>[] {long.class}, chunk);
		}

		private void setLevel(long chunk, int level) {
			call(LEVELS, "setLevel", new Class<?>[] {long.class, int.class}, chunk, level);
		}

		/** For the game nobody stands for a player. It hears of everybody who comes, but only of the last one who goes. */
		void enter(ChunkPos chunk) {
			if (distances == null) {
				addPlayer(SectionPos.of(chunk, 0), null);
			} else {
				distances.addPlayer(chunk.toLong());
			}
		}

		void leave(ChunkPos chunk) {
			if (distances == null) {
				removePlayer(SectionPos.of(chunk, 0), null);
			} else {
				distances.removePlayer(chunk.toLong());
			}
		}

		void see(int chunks) {
			if (distances != null) distances.setViewDistance(chunks);
			updatePlayerTickets(chunks);
		}

		/** What the server thread does once per tick. A chunk with a ticket is loaded one tick later. */
		void tick() {
			run(serverThread);
			if (distances != null) distances.update(this::level, this::setLevel);
			isUpdating = true;
			call(TRACKER, "runAllUpdates", new Class<?>[0]);
			isUpdating = false;
			for (long chunk : loading) serverThread.add(() -> queue.release(chunk, () -> { }, false));
			loading.clear();
		}

		void runQueue() {
			run(queueThread);
		}

		private static void run(Queue<Runnable> tasks) {
			for (Runnable task = tasks.poll(); task != null; task = tasks.poll()) task.run();
		}

		/** Nobody moves until there is nothing left to do. */
		void settle() {
			do {
				runQueue();
				tick();
			} while (!queueThread.isEmpty() || !serverThread.isEmpty());

			assertTrue(queue.getDebugStatus().contains("=[]"), queue::getDebugStatus);
		}

		/** How many chunks the two threads still know something about. */
		int remembered() {
			Map<Long, ?> queued = read(TRACKER, tracker, "queueLevels"), levels = read(LEVELS, tracker, "chunks");
			return queued.size() + levels.size();
		}

		@Override
		protected boolean isChunkToRemove(long chunk) {
			return false;
		}

		@Override
		protected ChunkHolder getChunk(long chunk) {
			return null;
		}

		@Override
		protected ChunkHolder updateChunkScheduling(long chunk, int level, ChunkHolder holder, int before) {
			return null;
		}
	}

	private void see(int chunks) {
		view = chunks;
		original.see(chunks);
		ours.see(chunks);
	}

	private void join(int x, int z) {
		ChunkPos chunk = new ChunkPos(x, z);
		players.add(chunk);
		original.enter(chunk);
		ours.enter(chunk);
	}

	private void leave(int player) {
		ChunkPos chunk = players.remove(player);
		if (players.contains(chunk)) return;

		original.leave(chunk);
		ours.leave(chunk);
	}

	private void move(int player, int x, int z) {
		leave(player);
		join(x, z);
		players.add(player, players.remove(players.size() - 1));
	}

	/** The thread of the queue does nothing meanwhile. */
	private void tick() {
		original.tick();
		ours.tick();
	}

	private void settle() {
		original.settle();
		ours.settle();
	}

	private LongSet inView() {
		LongSet ret = new LongOpenHashSet();

		for (ChunkPos player : players) {
			for (int x = -view; x <= view; x++) {
				for (int z = -view; z <= view; z++) ret.add(ChunkPos.asLong(player.x + x, player.z + z));
			}
		}

		return ret;
	}

	/** One step of everybody, somebody who jumps far away, somebody who comes or goes. */
	private void moveAtRandom(Random random) {
		for (int i = 0; i < players.size(); i++) {
			ChunkPos player = players.get(i);

			if (random.nextInt(20) == 0) {
				move(i, random.nextInt(24), random.nextInt(24));
			} else if (random.nextInt(3) == 0) {
				move(i, player.x + random.nextInt(3) - 1, player.z + random.nextInt(3) - 1);
			}
		}

		if (random.nextInt(8) != 0) return;

		if (players.size() > 3 || !players.isEmpty() && random.nextBoolean()) {
			leave(random.nextInt(players.size()));
		} else {
			join(random.nextInt(24), random.nextInt(24));
		}
	}

	@Test
	void theTicketsAreThoseOfTheGame() {
		for (int seed = 0; seed < 4; seed++) {
			Random random = new Random(seed);

			for (int step = 0; step < 60; step++) {
				if (random.nextInt(10) == 0) see(random.nextInt(20) == 0 ? 32 : 2 + random.nextInt(8));
				moveAtRandom(random);
				settle();
				assertEquals(original.tickets.chunks, ours.tickets.chunks);
				assertEquals(inView(), ours.tickets.chunks);
			}
		}
	}

	@Test
	void aChunkWithTwoPlayersIsLeftWhenBothHaveGone() {
		join(0, 0);
		join(0, 0);
		settle();
		leave(0);
		settle();
		assertEquals(WHOLE_VIEW, ours.tickets.chunks.size());
		leave(0);
		settle();
		assertEquals(new LongOpenHashSet(), ours.tickets.chunks);
		assertEquals(original.tickets.chunks, ours.tickets.chunks);
	}

	@Test
	void nearChunksComeFirst() {
		join(0, 0);
		settle();
		assertEquals(WHOLE_VIEW, ours.tickets.order.size());
		assertEquals(rings(original), rings(ours));
		assertEquals(rings(ours).stream().sorted().toList(), rings(ours));
	}

	private static List<Integer> rings(World world) {
		return world.tickets.order.longStream().mapToObj(chunk -> Math.max(Math.abs(ChunkPos.getX(chunk)), Math.abs(ChunkPos.getZ(chunk)))).toList();
	}

	/** In a diagonal flight a chunk at the corner comes into view and is gone a tick later. */
	@Test
	void aChunkThatWasInViewForAMomentGetsATicketLater() {
		join(0, 0);
		settle();
		move(0, 1, 0);
		tick();
		move(0, 1, 1);
		tick();
		settle();
		move(0, 20, 20);
		settle();
		move(0, 5, -5);
		settle();
		assertTrue(original.tickets.chunks.contains(ChunkPos.asLong(7, -6)));
		assertEquals(inView(), ours.tickets.chunks);
	}

	@Test
	void aLargerViewDistanceFindsWhatHasJustLeft() {
		join(0, 0);
		settle();
		move(0, 1, 0);
		tick();
		see(VIEW + 1);
		tick();
		settle();
		assertEquals(inView(), original.tickets.chunks);
		assertEquals(inView(), ours.tickets.chunks);
	}

	@Test
	void noChunkMissesItsTicketHoweverLateTheQueueIs() {
		for (int seed = 0; seed < 20; seed++) {
			Random random = new Random(seed);

			for (int step = 0; step < 30; step++) {
				if (random.nextInt(6) == 0) ours.see(view = 2 + random.nextInt(8));

				for (int late = random.nextInt(5); late >= 0; late--) {
					moveAtRandom(random);
					ours.tick();
				}

				ours.settle();
				assertEquals(inView(), ours.tickets.chunks, "seed " + seed + ", step " + step);
			}
		}
	}

	@Test
	void nothingIsLeftWhenEverybodyHasGone() {
		for (int seed = 0; seed < 20; seed++) {
			Random random = new Random(seed);

			for (int step = 0; step < 20; step++) {
				moveAtRandom(random);
				ours.tick();
			}

			while (!players.isEmpty()) leave(0);
			ours.settle();
			assertEquals(new LongOpenHashSet(), ours.tickets.chunks);
			assertEquals(0, ours.remembered());
		}
	}
}
