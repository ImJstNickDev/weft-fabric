/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;
import weftfabric.launch.Features.State;
import weftfabric.launch.SharedState;

/** Changes small classes with each treatment, loads them and runs them. */
public class SharedStatePassTest {
	private static final String OF_A_MOD = "some.mod.mixin.LevelMixin", OF_THE_FEATURE = "weftfabric.runtime.mixin.LevelAccess", OF_ANOTHER_FEATURE = "weftfabric.runtime.mixin.other.LevelMixin";
	private static final ClassFiles FILES = new ClassFiles(GovernanceTest::read);

	private final FeatureSwitch feature = feature("areas");

	private static FeatureSwitch feature(String name) {
		return new FeatureSwitch(new FeatureList.Feature(name, true, "", List.of("LevelAccess"), List.of(), null, null, null, List.of()), new FeatureSwitch.Choice(State.ON, "default", false));
	}

	private static void declare(FeatureSwitch feature, Class<?> declaration, Class<?> target) {
		SharedReader.read(FILES.find(Type.getInternalName(declaration)), List.of(target.getName()), FILES).forEach(member -> feature.add(member, target.getName()));
	}

	/** Java code cannot use the mark that Mixin leaves on a method, so {@link #read} makes it from this. */
	@interface From {
		/** The class name of the mixin. */
		String value();
	}

	private static byte[] read(String className) throws IOException {
		return FinalPass.run(GovernanceTest.read(className), node -> {
			for (MethodNode method : node.methods) {
				AnnotationNode from = Annotations.getInvisible(method, From.class);
				if (from != null) Annotations.setVisible(method, MixinMerged.class, "mixin", Annotations.getValue(from));
			}

			return true;
		});
	}

	private static void change(Class<?> type, FeatureSwitch... features) throws IOException {
		SharedStatePass.apply(read(type.getName()), List.of(features), FILES);
	}

	/** Runs {@code public static String play()} of a class below, with all classes of this file as the features want them. */
	private static String play(Class<?> type, FeatureSwitch... features) throws Exception {
		ClassLoader game = new ClassLoader(SharedStatePassTest.class.getClassLoader()) {
			@Override
			protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
				if (!name.startsWith(SharedStatePassTest.class.getName())) return super.loadClass(name, resolve);

				Class<?> loaded = findLoadedClass(name);
				if (loaded != null) return loaded;

				try {
					byte[] bytes = SharedStatePass.apply(read(name), List.of(features), FILES);
					return defineClass(name, bytes, 0, bytes.length);
				} catch (IOException e) {
					throw new ClassNotFoundException(name, e);
				}
			}
		};

		return (String) game.loadClass(type.getName()).getMethod("play").invoke(null);
	}

	/** A class of the game after all mixins. The marked methods come from mixins. */
	public static class Level {
		private int luck = 1;
		private double speed = 1.5;
		protected long time;
		private static boolean quiet;
		private final int size;

		Level(boolean isNew) {
			size = 16;
			time = 5;
			if (!isNew) return;

			speed = 2.5;
		}

		void roll() {
			luck = luck * 2 + 1;
			handler$abc000$mod$onRoll();
		}

		@From(OF_A_MOD)
		private void handler$abc000$mod$onRoll() {
			luck++;
			speed *= 2;
		}

		IntSupplier later() {
			return () -> luck;
		}

		double speed() {
			return speed;
		}

		int size() {
			return size;
		}

		static boolean turn() {
			quiet = !quiet;
			return quiet;
		}

		@From(OF_THE_FEATURE)
		int weft$luck() {
			return luck;
		}

		@From(OF_THE_FEATURE)
		void weft$luck(int value) {
			luck = value;
		}

		@From(OF_ANOTHER_FEATURE)
		int weft$twice() {
			return luck * 2;
		}

		String values(Watcher watcher) {
			return later().getAsInt() + " " + weft$twice() + " " + speed() + " " + watcher.look(this) + " " + turn() + " " + size();
		}

		public static String play() {
			Nether level = new Nether();
			Watcher watcher = new Watcher() { };
			Here.isOpen = true;
			level.roll();
			level.pass();
			Clock.tick(level);
			String ret = level.values(watcher);
			Here.isOpen = false;
			return ret + ", then " + level.values(watcher);
		}
	}

	/** Its code names this class for the field. */
	public static class Nether extends Level {
		Nether() {
			super(false);
		}

		void pass() {
			time += 10;
		}
	}

	/** Has another field with the same name. */
	public static class End extends Level {
		protected long time;

		End() {
			super(true);
			time = 3;
		}
	}

	public static class Clock {
		static void tick(Level level) {
			level.time++;
		}
	}

	public interface Watcher {
		default long look(Level level) {
			return level.time;
		}
	}

	/** What an area has instead of the fields of the level. It uses the real ones in the two ways that are allowed. */
	public static final class Here {
		private static boolean isOpen;
		private static int luck = 100;
		private static double speed = 0.5;
		private static long time = 1000;
		private static boolean quiet;

		public static int luck(Level level) {
			return isOpen ? luck : level.weft$luck();
		}

		public static void luck(Level level, int value) {
			if (isOpen) {
				luck = value;
			} else {
				level.weft$luck(value);
			}
		}

		public static double speed(Level level) {
			return isOpen ? speed : level.speed;
		}

		public static void speed(Level level, double value) {
			if (isOpen) {
				speed = value;
			} else {
				level.speed = value;
			}
		}

		public static long time(Object level) {
			return isOpen ? time : ((Level) level).time;
		}

		public static void time(Object level, long value) {
			if (isOpen) {
				time = value;
			} else {
				((Level) level).time = value;
			}
		}

		public static int size(Level level) {
			return isOpen ? 1 : level.size;
		}

		public static boolean quiet() {
			return isOpen ? quiet : Level.quiet;
		}

		public static void quiet(boolean value) {
			if (isOpen) {
				quiet = value;
			} else {
				Level.quiet = value;
			}
		}
	}

	@Mixin(Level.class)
	abstract static class LevelShared {
		@Shadow
		@SharedState.Context(by = Here.class, read = "luck", reads = 3, write = "luck", writes = 3)
		private int luck;
		@Shadow
		@SharedState.Context(by = Here.class, read = "speed", reads = 2, write = "speed", writes = 3)
		private double speed;
		@Shadow
		@SharedState.Context(by = Here.class, read = "time", reads = 3, write = "time", writes = 3)
		protected long time;
		@Shadow
		@SharedState.Context(by = Here.class, read = "quiet", reads = 2, write = "quiet", writes = 1)
		private static boolean quiet;
		/** Final, so what the constructor does stays as it is. */
		@Shadow
		@SharedState.Context(by = Here.class, read = "size", reads = 1)
		private int size;
	}

	@Test
	public void givesEveryAreaItsOwnValues() throws Exception {
		declare(feature, LevelShared.class, Level.class);
		assertEquals("4 8 3.0 16 true 16, then 4 8 3.0 16 false 16", play(Level.class));
		assertEquals("202 404 1.0 1011 true 1, then 1 2 1.5 5 true 16", play(Level.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	@Test
	public void leavesAFieldWithTheSameNameAlone() throws Exception {
		declare(feature, LevelShared.class, Level.class);
		byte[] bytes = read(End.class.getName());
		assertSame(bytes, SharedStatePass.apply(bytes, List.of(feature), FILES));
	}

	public static class Table {
		private final List<Boolean> held = new ArrayList<>();

		void put() {
			held.add(Thread.holdsLock(this));
			handler$abc000$mod$onPut();
		}

		@From(OF_A_MOD)
		private void handler$abc000$mod$onPut() {
			held.add(Thread.holdsLock(this));
		}

		void look() {
			held.add(Thread.holdsLock(this));
		}

		static boolean clear() {
			return Thread.holdsLock(Table.class);
		}

		public static String play() {
			Table table = new Table();
			table.put();
			table.look();
			return table.held + " " + clear();
		}
	}

	@Mixin(Table.class)
	abstract static class TableShared {
		@Shadow
		@SharedState.Lock(handlers = 1)
		abstract void put();

		@Shadow
		@SharedState.Lock
		static boolean clear() {
			throw new AssertionError();
		}
	}

	@Test
	public void locksAMethodWithItsHandlers() throws Exception {
		declare(feature, TableShared.class, Table.class);
		assertEquals("[false, false, false] false", play(Table.class));
		assertEquals("[true, true, false] true", play(Table.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	public static class Door implements Guarded {
		private final Thread owner = Thread.currentThread();

		boolean isOpen() {
			return Thread.currentThread() == owner;
		}

		BooleanSupplier later() {
			return () -> Thread.currentThread() == owner;
		}

		static String visitor() {
			return Thread.currentThread().getName();
		}

		/** A mod wraps this one, so MixinExtras moved the original code. */
		String keeper() {
			return wrapMethod$abc000$mod$around();
		}

		@From(OF_A_MOD)
		private String wrapMethod$abc000$mod$around() {
			return "wrapped " + keeper$mixinextras$wrapped$1();
		}

		private String keeper$mixinextras$wrapped$1() {
			return Thread.currentThread().getName();
		}

		String really() {
			return Thread.currentThread().getName();
		}

		public static String play() throws InterruptedException {
			Door door = new Door();
			List<Object> ret = new ArrayList<>();
			Thread stranger = new Thread(() -> ret.addAll(List.of(door.isOpen(), door.later().getAsBoolean(), door.guest(), visitor(), door.keeper(), door.really())), "stranger");
			stranger.start();
			stranger.join();
			return ret.toString();
		}
	}

	public interface Guarded {
		default String guest() {
			return Thread.currentThread().getName();
		}
	}

	public static final class Keys {
		public static Thread ask(Door door) {
			return door.owner;
		}

		public static Thread ask(Guarded guarded) {
			return new Thread("guest of a " + guarded.getClass().getSimpleName());
		}

		public static Thread ask() {
			return new Thread("visitor");
		}
	}

	@Mixin(Door.class)
	abstract static class DoorShared {
		@Shadow
		@SharedState.Thread(by = Keys.class, method = "ask", count = 1)
		abstract boolean isOpen();

		@Shadow
		@SharedState.Thread(by = Keys.class, method = "ask", count = 1)
		abstract BooleanSupplier later();

		@Shadow
		@SharedState.Thread(by = Keys.class, method = "ask", count = 1)
		static String visitor() {
			throw new AssertionError();
		}

		@Shadow
		@SharedState.Thread(by = Keys.class, method = "ask", count = 1)
		abstract String keeper();
	}

	@Mixin(Guarded.class)
	interface GuardedShared {
		@Shadow
		@SharedState.Thread(by = Keys.class, method = "ask", count = 1)
		String guest();
	}

	@Test
	public void answersTheQuestionForTheThread() throws Exception {
		declare(feature, DoorShared.class, Door.class);
		declare(feature, GuardedShared.class, Guarded.class);
		assertEquals("[false, false, stranger, stranger, wrapped stranger, stranger]", play(Door.class));
		assertEquals("[true, true, guest of a Door, visitor, wrapped " + Thread.currentThread().getName() + ", stranger]", play(Door.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	public static class Registry {
		static final Map<String, String> NAMES = new HashMap<>();
		private List<String> entries;

		Registry(boolean isEmpty) {
			entries = new ArrayList<>();
			if (isEmpty) return;

			entries.add("first");
		}

		@From(OF_A_MOD)
		private void handler$abc000$mod$onReload() {
			entries = new LinkedList<>(entries);
		}

		private static String show(Object table) {
			return table.getClass().getSimpleName() + table;
		}

		public static String play() {
			Registry registry = new Registry(false);
			String ret = show(NAMES) + " " + show(new Registry(true).entries) + " " + show(registry.entries);
			registry.handler$abc000$mod$onReload();
			return ret + " " + show(registry.entries);
		}
	}

	public static final class Tables {
		public static Map<String, String> safe(Map<String, String> original) {
			return new ConcurrentHashMap<>(original);
		}

		public static List<String> safe(List<String> original) {
			return new CopyOnWriteArrayList<>(original);
		}
	}

	@Mixin(Registry.class)
	abstract static class RegistryShared {
		@Shadow
		@SharedState.Replace(by = Tables.class, method = "safe", count = 1)
		static Map<String, String> NAMES;
		@Shadow
		@SharedState.Replace(by = Tables.class, method = "safe", count = 2)
		private List<String> entries;
	}

	@Test
	public void replacesTheObjectInAField() throws Exception {
		declare(feature, RegistryShared.class, Registry.class);
		assertEquals("HashMap{} ArrayList[] ArrayList[first] LinkedList[first]", play(Registry.class));
		assertEquals("ConcurrentHashMap{} CopyOnWriteArrayList[] CopyOnWriteArrayList[first] CopyOnWriteArrayList[first]", play(Registry.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	public static class Meter {
		private int count;
		private long total = 1;
		private double mean;
		private Object last;
		private static long all;

		void add(int value) {
			count++;
			total += value;
			mean = (double) total / count;
			last = value;
			all += value;
		}

		@Override
		public String toString() {
			return count + " " + total + " " + mean + " " + last + " " + all;
		}

		public static String play() {
			Meter meter = new Meter();
			meter.add(6);
			return Guard.SEEN + " then " + meter;
		}
	}

	public static final class Guard {
		static final List<String> SEEN = new ArrayList<>();

		public static void beforeWrite(Meter meter) {
			SEEN.add(meter.toString());
		}

		public static void beforeWrite() {
			SEEN.add("static");
		}
	}

	@Mixin(Meter.class)
	abstract static class MeterShared {
		@Shadow
		@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 1)
		private int count;
		@Shadow
		@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 2)
		private long total;
		@Shadow
		@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 1)
		private double mean;
		@Shadow
		@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 1)
		private Object last;
		@Shadow
		@SharedState.Check(by = Guard.class, method = "beforeWrite", count = 1)
		private static long all;
	}

	@Test
	public void asksBeforeEveryWrite() throws Exception {
		declare(feature, MeterShared.class, Meter.class);
		assertEquals("[] then 1 7 7.0 6 6", play(Meter.class));
		assertEquals("[0 0 0.0 null 0, 0 1 0.0 null 0, 1 1 0.0 null 0, 1 7 0.0 null 0, 1 7 7.0 null 0, static] then 1 7 7.0 6 6", play(Meter.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	public static class Purse {
		private long coins = 1;

		void earn(long value) {
			coins += value;
		}

		public static String play() {
			Purse purse = new Purse();
			purse.earn(5);
			return Bank.SEEN + " then " + purse.coins;
		}
	}

	public static final class Bank {
		static final List<Long> SEEN = new ArrayList<>();

		public static long coins(Purse purse) {
			return purse.coins;
		}

		public static void coins(Purse purse, long value) {
			purse.coins = value;
		}

		public static long twice(long original) {
			return original * 2;
		}

		public static void beforeWrite(Purse purse) {
			SEEN.add(purse.coins);
		}
	}

	@Mixin(Purse.class)
	abstract static class PurseShared {
		@Shadow
		@SharedState.Context(by = Bank.class, read = "coins", reads = 2, write = "coins", writes = 2)
		@SharedState.Replace(by = Bank.class, method = "twice", count = 2)
		@SharedState.Check(by = Bank.class, method = "beforeWrite", count = 2)
		private long coins;
	}

	@Test
	public void changesOneWriteInSeveralWays() throws Exception {
		declare(feature, PurseShared.class, Purse.class);
		assertEquals("[] then 6", play(Purse.class));
		assertEquals("[0, 2] then 14", play(Purse.class, feature));
		assertEquals(List.of(), feature.shared.problems());
	}

	@Mixin(Level.class)
	abstract static class WrongNumbers {
		@Shadow
		@SharedState.Context(by = Here.class, read = "luck", reads = 2, write = "luck", writes = 3)
		private int luck;
		@Shadow
		@SharedState.Context(by = Here.class, read = "quiet", reads = 2)
		private static boolean quiet;
	}

	@Test
	public void saysWhereItFoundTooMuch() throws Exception {
		declare(feature, WrongNumbers.class, Level.class);
		change(Level.class, feature);
		String level = Level.class.getName(), declaration = WrongNumbers.class.getName();
		assertEquals(List.of(
				"CONTEXT of " + level + ".luck in " + declaration + ": reads: 3 instead of 2, in " + level + ".roll, " + level + ".handler$abc000$mod$onRoll of " + OF_A_MOD + ", " + level + ".lambda$later$0",
				"CONTEXT of " + level + ".quiet in " + declaration + ": turn writes it, but the declaration has no method for that",
				"CONTEXT of " + level + ".quiet in " + declaration + ": writes: 1 instead of 0, in " + level + ".turn"), feature.shared.problems());
	}

	@Mixin(Level.class)
	abstract static class First {
		@Shadow
		@SharedState.Context(by = Here.class, read = "speed", reads = 2, write = "speed", writes = 3)
		private double speed;
	}

	@Mixin(Level.class)
	abstract static class Second {
		@Shadow
		@SharedState.Context(by = Here.class, read = "speed", reads = 2, write = "speed", writes = 3)
		private double speed;
	}

	@Test
	public void letsOnlyOneDeclarationReplaceAPlace() throws Exception {
		FeatureSwitch second = feature("second");
		declare(feature, First.class, Level.class);
		declare(second, Second.class, Level.class);
		change(Level.class, feature, second);
		assertEquals(List.of(), feature.shared.problems());

		String speed = "CONTEXT of " + Level.class.getName() + ".speed in ";
		assertEquals(List.of(speed + Second.class.getName() + ": the same code is already changed by " + speed + First.class.getName()), second.shared.problems());
	}

	public abstract static class Odd {
		abstract void hollow();

		Supplier<Thread> outside() {
			return () -> Thread.currentThread();
		}

		Supplier<Thread> reference() {
			return Thread::currentThread;
		}

		record Point(int x) { }
	}

	public static final class Answers {
		public static Thread ask(Odd odd) {
			return null;
		}

		public static int x(Odd.Point point) {
			return 0;
		}
	}

	@Mixin(Odd.class)
	abstract static class OddShared {
		@Shadow
		@SharedState.Lock
		abstract void hollow();

		@Shadow
		@SharedState.Lock
		abstract void missing();

		@Shadow
		@SharedState.Lock
		static Supplier<Thread> outside() {
			throw new AssertionError();
		}
	}

	@Mixin(Odd.class)
	abstract static class OddThread {
		@Shadow
		@SharedState.Thread(by = Answers.class, method = "ask", count = 1)
		abstract Supplier<Thread> outside();

		@Shadow
		@SharedState.Thread(by = Answers.class, method = "ask", count = 0)
		abstract Supplier<Thread> reference();
	}

	@Mixin(Odd.Point.class)
	abstract static class PointShared {
		@Shadow
		@SharedState.Context(by = Answers.class, read = "x", reads = 1)
		private int x;
	}

	@Mixin(Guarded.class)
	interface GuardedLock {
		@Shadow
		@SharedState.Lock
		String guest();
	}

	/** Declares a change, makes it and returns only the reasons, without the names of the declarations. */
	private static List<String> problems(Class<?> declaration, Class<?> target) throws IOException {
		FeatureSwitch feature = feature("odd");
		declare(feature, declaration, target);
		change(target, feature);
		return feature.shared.problems().stream().map(problem -> problem.replaceFirst("^.*" + declaration.getSimpleName() + ": ", "")).toList();
	}

	@Test
	public void refusesWhatItCannotChange() throws IOException {
		String noLock = "the JVM has no locks for a method without code or of an interface";
		assertEquals(List.of(noLock, "there is no such method", "it is not static"), problems(OddShared.class, Odd.class));
		assertEquals(List.of(noLock), problems(GuardedLock.class, Guarded.class));
		assertEquals(List.of("lambda$outside$0 asks for the thread, but does not know the object", "reference asks for the thread through a handle, which cannot be changed"), problems(OddThread.class, Odd.class));
		assertEquals(List.of("toString uses it through a handle, which cannot be changed", "hashCode uses it through a handle, which cannot be changed", "equals uses it through a handle, which cannot be changed"), problems(PointShared.class, Odd.Point.class));
	}
}
