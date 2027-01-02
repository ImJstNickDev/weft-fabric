/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.example;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/** Something that two areas use. The agent changes this class, because it is in none of its own packages. */
public class Things extends Parent {
	public static int total;
	public int count;
	public double weight;
	public long age;
	public volatile int seen;
	public volatile Map<String, Integer> latest = new HashMap<>();
	public final int fixed = 4;
	public final int[] numbers = new int[4];
	public int[][] table = new int[2][2];
	public List<String> names = new ArrayList<>();
	public final Map<String, Integer> places = new HashMap<>(Map.of("here", 1));
	public final Map<TimeUnit, Integer> units = new EnumMap<>(TimeUnit.class);
	public final List<String> slots = Arrays.asList(new String[3]);
	public final List<String> shared = Collections.synchronizedList(new ArrayList<>());
	public final ReentrantLock lock = new ReentrantLock();

	public int count() {
		return count;
	}

	/** Writes only if it has to. */
	public void fill(int place, int number) {
		if (numbers[place] != number) numbers[place] = number;
	}

	public synchronized void countAlone() {
		count++;
	}

	public void countWithMonitor() {
		synchronized (this) {
			count++;
		}
	}

	public void countWithLock() {
		lock.lock();

		try {
			count++;
		} finally {
			lock.unlock();
		}
	}

	public synchronized int fail() {
		count++;
		throw new IllegalStateException();
	}

	/** Puts a new map in the place of the old one, as everybody does who wants to read without a lock. */
	public void renew(String name) {
		Map<String, Integer> more = new HashMap<>(latest);
		more.put(name, 1);
		latest = more;
	}

	/** Two things of different size on the stack. */
	public void change(double newWeight, long newAge) {
		weight = newWeight;
		age = newAge;
	}

	public static void countAll() {
		total++;
	}

	/** Its static part fills a map in the middle of a turn. */
	public static final class Late {
		public static final Map<String, Integer> MAP = new HashMap<>();
		public static int filled;

		static {
			MAP.put("late", 1);
			filled = MAP.size();
		}

		private Late() {
		}
	}
}
