/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.awt.Point;
import java.lang.reflect.Method;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * A very small game. Each of its creatures changes something that all of them share, in a way that is easy to overlook. Nobody ever runs this code: the scan
 * reads it and has to find every one of these changes, and nothing else.
 */
final class Fixture {
	private Fixture() {
	}

	/** There is one level, and all creatures work on it at the same time. */
	static final class Level {
		final List<Creature> creatures = new ArrayList<>();
		final Board board = new Board();
		Thread thread;
		int changes;
		private final int[] numbers = new int[3];

		/** The turn of one creature. */
		void tick(Creature creature) {
			creature.tick(this);
		}

		int[] numbers() {
			return numbers;
		}

		/** Waits until all others stand. */
		String chunk() {
			return "chunk";
		}
	}

	/** What it changes in itself is nobody else's business. */
	static class Creature {
		int age;
		private final List<String> names = new ArrayList<>();
		private final Brain brain = new Brain();

		void tick(Level level) {
			age++;
			names.add("a");
			brain.thoughts++;
		}
	}

	/** Only a creature has one, so it belongs to the creature. */
	static final class Brain {
		int thoughts;
	}

	static final class FieldOfTheLevel extends Creature {
		@Override
		void tick(Level level) {
			level.changes++;
		}
	}

	static final class StaticField extends Creature {
		static int total;

		@Override
		void tick(Level level) {
			total++;
		}
	}

	static final class ArrayInStaticField extends Creature {
		static final int[] SCRATCH = new int[3];

		@Override
		void tick(Level level) {
			SCRATCH[0] = age;
		}
	}

	static final class ArrayBehindMethod extends Creature {
		@Override
		void tick(Level level) {
			level.numbers()[0]++;
		}
	}

	static final class MapInMap extends Creature {
		static final Map<String, Map<String, Integer>> TABLE = new HashMap<>();

		@Override
		void tick(Level level) {
			Map<String, Integer> row = TABLE.get("a");
			row.put("b", age);
		}
	}

	static final class Lambda extends Creature {
		static int runs;

		@Override
		void tick(Level level) {
			twice(() -> runs++);
		}

		private static void twice(Runnable action) {
			action.run();
			action.run();
		}
	}

	static final class MethodReference extends Creature {
		static final Set<String> SEEN = new HashSet<>();

		@Override
		void tick(Level level) {
			List.of("a", "b").forEach(SEEN::add);
		}
	}

	/** The lambda has no field, but it remembers how often it has run. */
	static final class LambdaThatRemembers extends Creature {
		static final Supplier<Integer> COUNTER = counter();

		static Supplier<Integer> counter() {
			int[] count = new int[1];
			return () -> count[0]++;
		}

		@Override
		void tick(Level level) {
			COUNTER.get();
		}
	}

	interface Goal {
		void start();
	}

	static final class CountingGoal implements Goal {
		static int started;

		@Override
		public void start() {
			started++;
		}
	}

	static final class InterfaceCall extends Creature {
		private final Goal goal = new CountingGoal();

		@Override
		void tick(Level level) {
			goal.start();
		}
	}

	/** Its interface belongs to the loader, which is not recorded. The loader calls it once when the server starts. */
	static final class Mod implements ScanTest.EntryPoint {
		static int heard;

		@Override
		public void start() {
			Listener.ALL.add(() -> heard++);
		}
	}

	static final class Listener extends Creature {
		static final List<Goal> ALL = new ArrayList<>();

		@Override
		void tick(Level level) {
			for (Goal listener : ALL) listener.start();
		}
	}

	static final class UsesAbsentClass extends Creature {
		@Override
		void tick(Level level) {
			ScanTest.Absent.start();
		}
	}

	/** A mixin adds a method with such a name to the class and a call to it. */
	static final class MixinHandler extends Creature {
		static Creature last;

		@Override
		void tick(Level level) {
			handler$zza000$fixture$onTick();
		}

		private void handler$zza000$fixture$onTick() {
			last = this;
		}
	}

	/** What changes is a field of a class that is not read. */
	static final class FieldOfALibrary extends Creature {
		static final Point PLACE = new Point();

		@Override
		void tick(Level level) {
			PLACE.x = age;
		}
	}

	static final class Box {
		static final Box EMPTY = new Box();
		int width;
	}

	/** It looks as if each creature had its own box. */
	static final class SharedBox extends Creature {
		private final Box box = Box.EMPTY;

		@Override
		void tick(Level level) {
			box.width = age;
		}
	}

	/** The class above declares the field, but only objects of the class below are shared. */
	abstract static class Tool {
		int uses;
	}

	static final class Hammer extends Tool {
		static final Hammer ONLY_ONE = new Hammer();
	}

	static final class FieldOfTheClassAbove extends Creature {
		@Override
		void tick(Level level) {
			Hammer.ONLY_ONE.uses++;
		}
	}

	static final class Diary {
		private final List<String> pages;

		Diary(List<String> pages) {
			this.pages = pages;
		}

		void write() {
			pages.add("a");
		}
	}

	/** Each creature has its own diary, but all diaries have the same pages. */
	static final class ListFromElsewhere extends Creature {
		static final List<String> PAGES = new ArrayList<>();
		private final Diary diary = new Diary(PAGES);

		@Override
		void tick(Level level) {
			diary.write();
		}
	}

	static final class InsideOptional extends Creature {
		static final Optional<List<String>> NOTES = Optional.of(new ArrayList<>());

		@Override
		void tick(Level level) {
			NOTES.ifPresent(notes -> notes.add("a"));
		}
	}

	static final class AnswerOfLambda extends Creature {
		static final List<String> HIDDEN = new ArrayList<>();
		static final Supplier<List<String>> WAY = () -> HIDDEN;

		@Override
		void tick(Level level) {
			WAY.get().add("a");
		}
	}

	static final class Names extends ArrayList<String> {
		private static final long serialVersionUID = 1;
	}

	static final class ListOfItsOwnKind extends Creature {
		static final Names NAMES = new Names();

		@Override
		void tick(Level level) {
			NAMES.add("a");
		}
	}

	static final class FirstValue extends Creature {
		static int next;
		static final ThreadLocal<Integer> NUMBER = new ThreadLocal<>() {
			@Override
			protected Integer initialValue() {
				return next++;
			}
		};

		@Override
		void tick(Level level) {
			age = NUMBER.get();
		}
	}

	/** Such a map throws old entries away whenever somebody looks into it. */
	static final class OnlyLooks extends Creature {
		static final Map<Creature, String> FORGETS = new WeakHashMap<>();

		@Override
		void tick(Level level) {
			FORGETS.get(this);
		}
	}

	static final class OldestEntry extends Creature {
		static int thrownOut;
		static final Map<String, String> CACHE = new LinkedHashMap<>() {
			private static final long serialVersionUID = 1;

			@Override
			protected boolean removeEldestEntry(Map.Entry<String, String> oldest) {
				thrownOut++;
				return size() > 9;
			}
		};

		@Override
		void tick(Level level) {
			CACHE.put("a", "b");
		}
	}

	static final class Order extends Creature {
		static int compared;
		static final Set<String> SORTED = new TreeSet<>((one, other) -> {
			compared++;
			return one.compareTo(other);
		});

		@Override
		void tick(Level level) {
			SORTED.contains("a");
		}
	}

	static final class CountDown extends AbstractList<String> {
		static int asked;

		@Override
		public String get(int index) {
			asked++;
			return "a";
		}

		@Override
		public int size() {
			return 3;
		}
	}

	static final class ListForLibrary extends Creature {
		@Override
		void tick(Level level) {
			String.join(",", new CountDown());
		}
	}

	static final class Key {
		static int hashed;

		@Override
		public int hashCode() {
			return hashed++;
		}

		@Override
		public boolean equals(Object other) {
			return this == other;
		}
	}

	static final class KeyOfMap extends Creature {
		static final Map<Key, String> KEYS = Map.of();

		@Override
		void tick(Level level) {
			KEYS.get(new Key());
		}
	}

	static final class Reflection extends Creature {
		static Method method;

		@Override
		void tick(Level level) {
			try {
				method.invoke(this);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
	}

	static final class AsksForThread extends Creature {
		@Override
		void tick(Level level) {
			if (Thread.currentThread() != level.thread) age++;
		}
	}

	static final class UnknownFunction extends Creature {
		static Object plugin;

		@Override
		void tick(Level level) {
			((Runnable) plugin).run();
		}
	}

	/** A table that needs a lock. */
	static final class Board {
		private final Map<String, Integer> points = new HashMap<>();

		/** Asks for a chunk in the middle of the change. */
		void addAndAsk(String name, Level level) {
			points.put(name, 1);
			level.chunk();
		}

		void add(String name) {
			points.put(name, 1);
		}

		int get(String name) {
			return points.get(name);
		}
	}

	static final class Player extends Creature {
		static final Map<String, String> CHUNKS = new ConcurrentHashMap<>();

		@Override
		void tick(Level level) {
			level.board.addAndAsk("a", level);
			level.board.add("b");
			age = level.board.get("a");
			CHUNKS.computeIfAbsent("a", key -> level.chunk());
		}
	}
}
