/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import weftfabric.testkit.agent.Streams;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.ValueInput;

/**
 * Gives every turn its own luck, so that a machine does the same whatever happens in other places of the world.
 *
 * <p>In the game one generator serves a whole level and one counter numbers all entities. One more random number in one
 * machine then changes all others, and as soon as two places run at the same time nothing could be compared. In a run
 * with boxes each turn of an entity, a chunk, a block entity, a scheduled tick or a block event gets generators and
 * entity numbers that depend only on the seed, the tick and what the turn belongs to. A test that finds a difference in
 * one machine then knows that something reached it that did not reach it before.
 *
 * <p>Several area threads can have turns at once. A late call is made by another thread, so the turn goes there with it.
 */
public final class Turns {
	private static final long STEP = 0x9E3779B97F4A7C15L;
	/** So many turns of each kind prove that the game gets the luck that we give them. */
	private static final int CHECKED = 500;
	/** What {@code Level.getBlockRandomPos} makes of {@code Level.randValue}. */
	private static final int FACTOR = 3, SUMMAND = 1013904223;
	/** All entity numbers that were handed out. Two turns must never get the same one. */
	private static final Set<Integer> NUMBERS = ConcurrentHashMap.newKeySet();
	/** How often a key was used in this tick. Two equal commands must not give two entities the same id. */
	private static final Map<Long, Integer> USED = new ConcurrentHashMap<>();
	/** The turn that this thread is in; its key is 0 outside of all turns. */
	private static final ThreadLocal<Turn> CURRENT = ThreadLocal.withInitial(Turn::new);
	/** Random numbers without a seed that turns took on other threads than that of the server. */
	private static final AtomicLong DRAWS = new AtomicLong();
	/** How many turns were checked: at rest and while areas run. */
	private static final AtomicInteger CHECKS = new AtomicInteger(), AREA_CHECKS = new AtomicInteger();

	private static boolean active;
	private static long seed;
	private static int tick;
	private static Thread server;

	private Turns() {
	}

	/** From now on every turn has its own luck. */
	static void start(Iterable<ServerLevel> levels, long scenarioSeed) {
		seed = scenarioSeed;
		server = Thread.currentThread();

		for (ServerLevel level : levels) {
			for (Entity entity : level.getAllEntities()) {
				NUMBERS.add(entity.getId());
			}
		}

		active = true;
	}

	/** To be called before anything of this tick happens. */
	static void startTick(int number) {
		tick = number;
		USED.clear();
	}

	public static boolean isActive() {
		return active;
	}

	public static void run(ServerLevel level, String kind, long place, Runnable work) {
		call(level, kind, place, () -> {
			work.run();
			return null;
		});
	}

	/** Runs something with the luck that belongs to it. A turn inside a turn has its own as well. */
	public static <T> T call(ServerLevel level, String kind, long place, Supplier<T> work) {
		if (!active) return work.get();

		Turn turn = CURRENT.get();
		long outerKey = turn.key;
		long outerDraws = turn.draws;
		long key = new Hash().add(seed).add(tick).add(level.dimension().location().toString()).add(kind).add(place).value();
		int times = USED.merge(key, 1, Integer::sum);
		if (times > 1) key = new Hash().add(key).add(times).value();

		long drawsBefore = Streams.draws();
		long outerStream = Streams.enter(key);
		turn.key = key;
		turn.draws = 0;
		AtomicInteger checks = Engine.isInTurn() ? AREA_CHECKS : CHECKS;
		if (checks.get() < CHECKED && checks.incrementAndGet() <= CHECKED) check(level, key);
		seed(level, key);

		try {
			return work.get();
		} finally {
			turn.key = outerKey;
			turn.draws = outerDraws;
			Streams.leave(outerStream);
			if (outerKey == 0 && Thread.currentThread() != server) DRAWS.addAndGet(Streams.draws() - drawsBefore);
			// what comes next must not depend on this turn, not even on the fact that there was one
			seed(level, outerKey == 0 ? new Hash().add(seed).add(tick).add(level.dimension().location().toString()).value() : new Hash().add(outerKey).add(key).value());
		}
	}

	/**
	 * Both belong to the area whose turn it is, if there is one: the engine leads everybody who uses these two fields of a level
	 * there, and us too.
	 */
	private static void seed(ServerLevel level, long key) {
		level.random.setSeed(Streams.mix(key));
		level.randValue = (int) Streams.mix(key + 1);
	}

	/** If the game read its luck somewhere else than we write it, every comparison would still be equal, and would prove nothing. */
	private static void check(ServerLevel level, long key) {
		seed(level, key);
		BlockPos pos = level.getBlockRandomPos(0, 0, 0, 15);
		int drawn = level.getRandom().nextInt();
		int value = (int) Streams.mix(key + 1) * FACTOR + SUMMAND >> 2;

		if (pos.getX() != (value & 15) || pos.getZ() != (value >> 8 & 15) || drawn != new LegacyRandomSource(Streams.mix(key)).nextInt()) {
			System.out.println("weft-testkit: the game does not get the random numbers that belong to a turn");
			System.out.flush();
			Runtime.getRuntime().halt(1); // an exception would get lost in the turn
		}
	}

	/**
	 * A call that another thread makes for this turn, while this thread waits. It takes the turn with it, also its numbers, and
	 * afterwards the turn goes on behind them as if it had made the call itself.
	 */
	public static <T> Supplier<T> takeAlong(Supplier<T> call) {
		if (!active) return call;

		Turn turn = CURRENT.get();
		Streams.Stream stream = Streams.own();
		return () -> {
			Turn own = CURRENT.get();
			Streams.Stream ownStream = Streams.swap(stream);
			CURRENT.set(turn);

			try {
				return call.get();
			} finally {
				CURRENT.set(own);
				Streams.swap(ownStream);
			}
		};
	}

	/** How many numbers without a seed the game took. Differs as soon as somebody uses one more. */
	static long draws() {
		return Streams.draws() + DRAWS.get();
	}

	/** The number of a new entity. Outside of a turn the game counts on. */
	public static int nextNumber(IntSupplier original) {
		Turn turn = CURRENT.get();
		if (!active || turn.key == 0) return remember(original.getAsInt());

		return remember(turn.next());
	}

	/** Makes an entity from a file. Some mods take random numbers in its constructor, before it knows which one it is. */
	public static Optional<Entity> load(Level level, ValueInput data, Supplier<Optional<Entity>> original) {
		UUID id = active && level instanceof ServerLevel ? data.read("UUID", UUIDUtil.CODEC).orElse(null) : null;
		if (id == null) return original.get();

		return call((ServerLevel) level, "entity from a file", Streams.mix(id.getMostSignificantBits()) ^ id.getLeastSignificantBits(), original);
	}

	/** An entity that comes from a file: its number may only depend on which entity it is. */
	public static void loaded(Entity entity) {
		if (active) {
			long key = new Hash().add(seed).add(tick).add(entity.getUUID().getMostSignificantBits()).add(entity.getUUID().getLeastSignificantBits()).value();
			entity.setId(remember((int) (key >>> 33)));
			entity.random.setSeed(Streams.mix(key));
		}
	}

	private static int remember(int number) {
		while (active && (number == 0 || !NUMBERS.add(number))) {
			number = number + 1 & Integer.MAX_VALUE;
		}

		return number;
	}

	/** Loot takes its luck from a sequence that all drops of one kind share. In a turn it is one of its own. */
	public static RandomSource sequence(ResourceLocation id, Supplier<RandomSource> original) {
		Turn turn = CURRENT.get();
		return !active || turn.key == 0 ? original.get() : RandomSource.create(new Hash().add(turn.key).add(id.toString()).add(++turn.draws).value());
	}

	private static final class Turn {
		private long key;
		private long draws;

		private int next() {
			return (int) (Streams.mix(key + STEP * ++draws) >>> 33);
		}
	}
}
