/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.probe;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Supplier;

import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;
import weftfabric.testkit.agent.Touch;

import net.minecraft.server.level.ServerLevel;

/**
 * What the engine for areas does right now. Our mixins into the engine tell it, so on stock Fabric and with one thread nobody
 * ever calls this. The words are those of docs/threads.md.
 */
public final class Engine {
	static final int NOBODY = -1;
	/** Whether to look for things that two areas touch in the same round. Only possible while one thread runs all areas. */
	private static final boolean TOUCHES = Scenario.CURRENT != null && Scenario.CURRENT.touches;
	/** The area for which a thread works. */
	private static final ThreadLocal<Integer> AREA = ThreadLocal.withInitial(() -> NOBODY);
	/** Areas that stand in the middle of a turn, because they wait for a late call. */
	private static final Set<Integer> WAITING = ConcurrentHashMap.newKeySet();
	private static final AtomicLong LATE_CALLS = new AtomicLong(), TURNS = new AtomicLong();

	private static long forks, rounds, aloneTurns, endings;
	private static Thread server;
	/** The ground of the level whose areas run, null at rest. Only the server thread writes this and the next one, while all others stand. */
	@Nullable
	private static volatile Object ground;
	private static volatile boolean isFrozen;
	/** Grows with every round and every rest. */
	private static volatile long stage;

	private Engine() {
	}

	/** A round is about to start, or with null it is over. */
	public static void open(@Nullable Object newGround) {
		ground = newGround;
		server = Thread.currentThread();

		if (newGround != null) {
			rounds++;
			if (TOUCHES) Touch.startRound();
		}
	}

	public static void freeze(boolean frozen) {
		stage++; // only by the server thread
		isFrozen = frozen;
	}

	/** Goes on with the turns of this area. The engine says so again in every round. */
	public static void enter(Object area) {
		int number = (int) read(Names.NUMBER, area);

		if (isFrozen && Thread.currentThread() != server) {
			Quiet.watch(Thread.currentThread());
			Pressure.join();
		}

		if (isFrozen && TOUCHES) Touch.enter(number);

		AREA.set(number);
	}

	public static void leave() {
		AREA.set(NOBODY);
		if (TOUCHES) Touch.leave();
	}

	public static void endFork(int turnsAlone) {
		forks++;
		aloneTurns += turnsAlone;
	}

	public static void countTurn() {
		TURNS.incrementAndGet();
	}

	/** On the server thread: a turn has read a chunk of another area or done what nobody expected, and the round ends with it. */
	public static void countEnding() {
		endings++;
	}

	static boolean isRoundOpen() {
		return ground != null;
	}

	static long stage() {
		return stage;
	}

	static int area() {
		return AREA.get();
	}

	/** Whether this thread is in a turn while other areas may run. */
	static boolean isInTurn() {
		return isFrozen && AREA.get() != NOBODY;
	}

	/** Makes a late call in the way of the engine. The luck of the turn goes along. */
	public static <T> T lateCall(Supplier<T> work, Function<Supplier<T>, T> call) {
		int area = AREA.get();
		Supplier<T> withTurn = Turns.takeAlong(work);
		LATE_CALLS.incrementAndGet();
		WAITING.add(area);
		Pressure.stall();
		int watched = TOUCHES ? Touch.leave() : 0; // nobody else runs until the call is over

		try {
			return call.apply(withTurn);
		} finally {
			if (TOUCHES) Touch.resume(watched);
			WAITING.remove(area);
			Pressure.stall();
		}
	}

	/** Only in a turn: the server thread does this while all others stand. */
	static void callAtRest(Runnable work) {
		Object here = call(Names.GET_HERE, null);
		call(Names.CALL_AT_REST, here, (Supplier<?>) () -> {
			work.run();
			return null;
		});
	}

	/** On the server thread in a late call: whether an area has this land, and no turn of it stands in the middle. */
	static boolean isBetweenTurns(int chunkX, int chunkZ) {
		Object cell = call(Names.CELL_AT, call(Names.LAND, ground), chunkX, chunkZ);
		Object area = cell == null ? null : read(Names.AREA, cell);
		return area != null && !WAITING.contains((int) read(Names.NUMBER, area));
	}

	static ServerLevel level() {
		return (ServerLevel) call(Names.LEVEL, ground);
	}

	/** For the result. A run with areas in which no turn had company has tested nothing. */
	static JsonObject count() {
		JsonObject counts = new JsonObject();
		counts.addProperty("forks", forks);
		counts.addProperty("rounds", rounds);
		counts.addProperty("turns", TURNS.get());
		counts.addProperty("aloneTurns", aloneTurns);
		counts.addProperty("lateCalls", LATE_CALLS.get());
		counts.addProperty("endings", endings);
		return counts;
	}

	private static Object call(Method method, @Nullable Object on, Object... arguments) {
		try {
			return method.invoke(on, arguments);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("the engine has changed", e);
		}
	}

	private static Object read(Field field, Object from) {
		try {
			return field.get(from);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException("the engine has changed", e);
		}
	}

	/** Most of the engine is not public. Looked up when it is used for the first time. */
	private static final class Names {
		static final Method GET_HERE = method("Here", "get"), CALL_AT_REST = method("Here", "callAtRest", Supplier.class);
		static final Method LAND = method("LevelGround", "land"), LEVEL = method("LevelGround", "level"), CELL_AT = method("Land", "cellAt", int.class, int.class);
		static final Field AREA = field("Cell", "area"), NUMBER = field("Area", "number");

		private static Class<?> type(String name) throws ClassNotFoundException {
			return Class.forName("weftfabric.runtime.areas." + name);
		}

		private static Method method(String type, String name, Class<?>... parameters) {
			try {
				Method method = type(type).getDeclaredMethod(name, parameters);
				method.setAccessible(true);
				return method;
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("the engine has changed", e);
			}
		}

		private static Field field(String type, String name) {
			try {
				Field field = type(type).getDeclaredField(name);
				field.setAccessible(true);
				return field;
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException("the engine has changed", e);
			}
		}
	}
}
