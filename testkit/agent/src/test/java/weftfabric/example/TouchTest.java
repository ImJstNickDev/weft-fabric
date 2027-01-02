/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import weftfabric.runtime.areas.TakesLock;
import weftfabric.testkit.agent.Races;
import weftfabric.testkit.agent.Touch;

/** Runs in a JVM with the option "touches", see build.gradle. So this class is watched as well. */
class TouchTest {
	private final Things things = new Things();
	private final ThreadLocal<Things> own = ThreadLocal.withInitial(Things::new);
	private String test;

	@BeforeEach
	void start(TestInfo info) {
		test = info.getTestMethod().orElseThrow().getName();
	}

	private static void turn(int area, Runnable work) {
		Touch.enter(area);

		try {
			work.run();
		} finally {
			Touch.leave();
		}
	}

	/** Two areas have a turn in the same round, and once more now that somebody watches. Returns the races that come from this test. */
	private List<String> races(Runnable first, Runnable second) {
		for (int i = 0; i < 2; i++) {
			Touch.startRound();
			turn(7, first);
			turn(9, second);
		}

		return Races.report().stream().filter(race -> race.contains("lambda$" + test + "$")).toList();
	}

	private void assertRace(String field, Runnable first, Runnable second) {
		List<String> found = races(first, second).stream().filter(race -> race.startsWith("weftfabric.example." + field + "\t")).toList();
		assertEquals(1, found.size(), field);
		String[] parts = found.get(0).split("\t");
		assertEquals(7, parts.length);
		assertTrue(parts[3].startsWith("area 7 ") && parts[4].contains("lambda$" + test), parts[3] + parts[4]);
		assertTrue(parts[5].startsWith("area 9 ") && parts[6].contains("lambda$" + test), parts[5] + parts[6]);
	}

	private void assertFine(Runnable first, Runnable second) {
		assertEquals(List.of(), races(first, second));
	}

	@Test
	void readByBoth() {
		Runnable read = () -> things.names.contains(things.title + things.count + things.numbers[0] + things.age + Things.total);
		assertFine(read, read);
	}

	@Test
	void writeAndRead() {
		assertRace("Things.count", () -> things.count = 1, () -> things.count());
	}

	@Test
	void readAndWrite() {
		assertRace("Things.count", () -> things.count(), () -> things.count++);
	}

	@Test
	void twoObjects() {
		Things other = new Things();
		assertFine(() -> things.count++, () -> other.count++);
	}

	@Test
	void twoRounds() {
		Runnable write = () -> things.count++;

		for (int area = 0; area < 3; area++) {
			Touch.startRound();
			turn(area, write);
		}

		assertEquals(List.of(), Races.report().stream().filter(race -> race.contains(test)).toList());
	}

	@Test
	void atRest() {
		assertFine(() -> things.count++, () -> {
			int before = Touch.leave();
			things.count++;
			Touch.resume(before);
		});
	}

	@Test
	void wideValues() {
		assertRace("Things.weight", () -> things.change(1, 2), () -> things.change(3, 4));
		assertRace("Things.age", () -> things.change(1, 2), () -> things.change(3, 4));
		assertEquals(3, things.weight);
		assertEquals(4, things.age);
	}

	@Test
	void collectionInVolatileField() {
		assertFine(() -> things.renew("new"), () -> things.latest.get("new"));
		assertRace("Things.latest", () -> things.latest.get("new"), () -> things.latest.put("newer", 1));
	}

	@Test
	void staticField() {
		assertRace("Things.total", () -> Things.countAll(), () -> Things.total++);
	}

	@Test
	void fieldOfTheParent() {
		assertRace("Parent.title", () -> things.title = "a", () -> things.title = "b");
	}

	/** ASM is not watched, so its fields have no marks. */
	@Test
	void fieldOfAnotherLibrary() {
		ClassNode node = new ClassNode();
		assertFine(() -> node.name = "a", () -> node.name = "b");
		assertEquals("b", node.name);
	}

	/** As in some classes of the game. */
	@Test
	void lockedMethodWithCodeThatNobodyReaches() throws ReflectiveOperationException {
		ClassWriter writer = new ClassWriter(0);
		writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "weftfabric/example/Made", null, "java/lang/Object", null);

		MethodVisitor start = writer.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
		start.visitVarInsn(Opcodes.ALOAD, 0);
		start.visitMethodInsn(Opcodes.INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false);
		start.visitInsn(Opcodes.RETURN);
		start.visitMaxs(1, 1);

		MethodVisitor locked = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_SYNCHRONIZED, "one", "()I", null, null);
		locked.visitInsn(Opcodes.ICONST_1);
		locked.visitInsn(Opcodes.IRETURN);
		locked.visitFrame(Opcodes.F_FULL, 0, null, 0, null);
		locked.visitInsn(Opcodes.ICONST_M1);
		locked.visitInsn(Opcodes.IRETURN);
		locked.visitMaxs(1, 1);

		Class<?> made = new ClassLoader(getClass().getClassLoader()) {
			private Class<?> define(byte[] bytes) {
				return defineClass("weftfabric.example.Made", bytes, 0, bytes.length);
			}
		}.define(writer.toByteArray());
		assertEquals(1, made.getMethod("one").invoke(made.getConstructor().newInstance()));
	}

	@Test
	void array() {
		assertRace("Things.numbers", () -> things.fill(1, 1), () -> things.fill(1, 2));
		assertRace("Things.table", () -> things.table[1][1] = 1, () -> things.table[0][1]++);
	}

	@Test
	void arrayThatStays() {
		assertFine(() -> things.fill(1, 0), () -> things.fill(2, 0));
	}

	@Test
	void volatileAndFinal() {
		assertFine(() -> things.seen = things.fixed, () -> things.seen = things.fixed);
	}

	@Test
	void collections() {
		assertRace("Things.names", () -> things.names.add("a"), () -> things.names.size());
		assertRace("Things.places", () -> things.places.get("here"), () -> things.places.put("there", 2));
		assertRace("Things.units", () -> things.units.put(TimeUnit.DAYS, 1), () -> things.units.isEmpty());
		assertRace("Things.slots", () -> things.slots.set(1, "a"), () -> things.slots.get(2));
	}

	@Test
	void collectionsThatStay() {
		Runnable read = () -> {
			things.places.computeIfAbsent("here", key -> 2);
			things.places.forEach((key, value) -> { });
			for (String name : things.names) name.isEmpty();
		};
		assertFine(read, read);
	}

	@Test
	void iteratorAndView() {
		assertRace("Things.names", () -> things.names.iterator().hasNext(), () -> things.names.clear());
		assertRace("Things.places", () -> things.places.keySet().size(), () -> things.places.values().clear());
	}

	@Test
	void sameLock() {
		assertFine(() -> things.countAlone(), () -> things.countWithMonitor());
		assertFine(() -> things.countWithLock(), () -> things.countWithLock());
		assertFine(() -> things.shared.add("a"), () -> things.shared.add("b"));
		assertFine(() -> assertThrows(IllegalStateException.class, things::fail), () -> things.countAlone());
	}

	@Test
	void lockThatTheEngineTakes() {
		Runnable count = () -> TakesLock.around(things, () -> things.count++);
		assertFine(count, () -> things.countAlone());
		assertRace("Things.count", count, () -> things.count++);
	}

	@Test
	void otherLock() {
		assertRace("Things.count", () -> things.countAlone(), () -> things.countWithLock());
	}

	@Test
	void lockOnOneSide() {
		assertRace("Things.count", () -> things.countAlone(), () -> things.count++);
	}

	@Test
	void lockThatIsGivenBack() {
		assertRace("Things.count", () -> assertThrows(IllegalStateException.class, things::fail), () -> things.count++);
	}

	@Test
	void classThatStarts() {
		assertFine(() -> Things.Late.MAP.get("late"), () -> Things.Late.MAP.get("" + Things.Late.filled));
	}

	@Test
	void threadLocal() {
		own.get().count = 5;
		assertFine(() -> own.get().count++, () -> own.get().count++);
		assertEquals(5, own.get().count);
	}

	@Test
	void otherThreads() throws InterruptedException {
		Touch.startRound();
		turn(7, () -> things.count++);
		Touch.enter(9);
		Thread other = new Thread(() -> things.count++);
		other.start();
		other.join();
		Touch.leave();
		assertEquals(List.of(), Races.report().stream().filter(race -> race.contains(test)).toList());
	}

	@Test
	void unknownObject() {
		Things none = null;
		assertFine(() -> assertThrows(NullPointerException.class, () -> none.count++), () -> assertNull(Map.of().get("nothing")));
	}
}
