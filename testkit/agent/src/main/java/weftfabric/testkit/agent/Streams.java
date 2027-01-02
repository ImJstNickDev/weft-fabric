/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.ref.WeakReference;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

/**
 * Repeatable numbers for every place where the JDK or Minecraft would invent a seed.
 *
 * <p>Each thread has its own stream, which depends only on the seed of the run and on the name of the thread. So a worker
 * thread that runs at another moment than last time cannot change what the server thread gets.
 */
public final class Streams {
	private static final long GAMMA = 0x9E3779B97F4A7C15L;
	private static final int ORIGIN_FRAMES = 4;
	private static final StackWalker WALKER = StackWalker.getInstance();

	private static final ThreadLocal<Stream> CURRENT = new ThreadLocal<>() {
		@Override
		protected Stream initialValue() {
			return new Stream();
		}
	};

	// all guarded by LOCK, except that a thread may see a new epoch before the lock is free
	private static final Object LOCK = new Object();
	private static final Map<String, Integer> THREADS = new HashMap<>();
	private static final Map<String, Integer> ORIGINS = new HashMap<>();
	private static List<Generator> earlier = new ArrayList<>();
	private static long seed;
	private static volatile int epoch;

	private Streams() {
	}

	/** Starts all streams again from this seed. */
	public static void restart(long newSeed) {
		synchronized (LOCK) {
			THREADS.clear();
			seed = newSeed;
			epoch++;
		}
	}

	/** Like {@link #restart}, but generators that exist already are seeded again as well. */
	public static void reset(long newSeed) {
		synchronized (LOCK) {
			restart(newSeed);

			if (earlier != null) {
				for (Generator generator : earlier) {
					Random random = generator.random.get();

					if (random != null) {
						random.setSeed(mix(newSeed ^ generator.origin));
					}
				}

				earlier = null; // from now on new generators get their seed from the streams of this run
			}
		}
	}

	/** From now on this thread gets the numbers that belong to this key. Returns what {@link #leave} needs to go on as before. */
	public static long enter(long key) {
		Stream stream = current();
		long before = stream.state;
		stream.goTo(mix(seed ^ key));
		return before;
	}

	public static void leave(long before) {
		current().goTo(before);
	}

	/**
	 * A class fills its static fields when somebody needs it for the first time. What it takes then depends only on its name, so the
	 * turn in which that happens gets the same numbers as if it were not the first one.
	 */
	public static void enterClass(String name) {
		long before = enter(name.hashCode() * GAMMA);
		current().beforeClasses.push(before);
	}

	public static void leaveClass() {
		leave(current().beforeClasses.pop());
	}

	/** What this thread has. While it waits, another one can go on with it. */
	public static Stream own() {
		return current();
	}

	/** From now on this thread goes on with the numbers of a thread that waits. Returns what it had before. */
	public static Stream swap(Stream stream) {
		Stream before = current();
		CURRENT.set(stream);
		return before;
	}

	/** The next number of this thread, already mixed. */
	public static long nextSeed() {
		Stream stream = current();
		stream.draws++;
		return mix(stream.state += GAMMA);
	}

	/** How many numbers this thread took since the last reset: differs as soon as somebody used unseeded randomness. */
	public static long draws() {
		return current().draws;
	}

	/** A generator for one draw or one shuffle of this thread, in place of the ones that the JDK shares between all threads. */
	public static Random random() {
		Stream stream = current();
		stream.draws++;
		return stream.random;
	}

	public static void nextBytes(byte[] bytes) {
		for (int i = 0; i < bytes.length;) {
			long bits = nextSeed();

			for (int end = Math.min(i + 8, bytes.length); i < end; bits >>>= 8) {
				bytes[i++] = (byte) bits;
			}
		}
	}

	/**
	 * Stands for {@link System#identityHashCode} in the classes that sort by it, because that number is a new one in every
	 * JVM. Only what has a name can have a better one.
	 */
	public static int hash(Object value) {
		if (value instanceof Enum<?> constant) {
			return constant.getDeclaringClass().getName().hashCode() * 31 + constant.name().hashCode();
		}

		return value instanceof StableHash ? value.hashCode() : System.identityHashCode(value);
	}

	/** Called for every {@code new Random()}. */
	public static void created(Random random) {
		synchronized (LOCK) {
			// the one instance of ThreadLocalRandom has no seed of its own
			if (earlier != null && !(random instanceof java.util.concurrent.ThreadLocalRandom)) {
				earlier.add(new Generator(new WeakReference<>(random), origin()));
			}
		}
	}

	/** A number for the calling place in the code and for how often it was there: the same in every run. */
	public static long origin() {
		String place = WALKER.walk(frames -> frames
				.filter(frame -> !isInfrastructure(frame.getClassName()))
				.limit(ORIGIN_FRAMES)
				.map(frame -> frame.getClassName() + ":" + frame.getLineNumber())
				.collect(Collectors.joining(" ")));

		synchronized (LOCK) {
			int visit = ORIGINS.merge(place, 1, Integer::sum);
			return mix(place.hashCode() * GAMMA + visit);
		}
	}

	private static boolean isInfrastructure(String name) {
		return name.startsWith("java.") || name.startsWith("jdk.") || name.startsWith("sun.")
				|| name.startsWith("weftfabric.") || name.startsWith("net.fabricmc.loader.");
	}

	private static Stream current() {
		Stream stream = CURRENT.get();

		if (stream.epoch != epoch) {
			stream.restart();
		}

		return stream;
	}

	/** The finalizer of MurmurHash3. */
	public static long mix(long bits) {
		bits = (bits ^ bits >>> 33) * 0xFF51AFD7ED558CCDL;
		bits = (bits ^ bits >>> 33) * 0xC4CEB9FE1A85EC53L;
		return bits ^ bits >>> 33;
	}

	private record Generator(WeakReference<Random> random, long origin) {
	}

	/** The numbers of one thread. */
	public static final class Stream {
		private int epoch = -1;
		private long state;
		private long draws;
		private Random random;
		/** What to go on with after the class that fills its static fields now. That one may need others first. */
		private final Deque<Long> beforeClasses = new ArrayDeque<>();

		private Stream() {
		}

		private void restart() {
			String name = Thread.currentThread().getName();

			synchronized (LOCK) {
				int visit = THREADS.merge(name, 1, Integer::sum);
				epoch = Streams.epoch;
				state = mix(seed ^ mix(name.hashCode() * GAMMA + visit));
			}

			draws = 0;
			random = new Random(mix(state));
		}

		private void goTo(long newState) {
			state = newState;
			random.setSeed(mix(newState));
		}
	}
}
