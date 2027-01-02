/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

class CheckTest {
	/** A creature that comes with the next version of a mod. */
	static final class NewCreature extends Fixture.Creature {
		@Override
		void tick(Fixture.Level level) {
			level.numbers();
		}
	}

	private static final String CALLERS = "the code that calls this is not the one for which somebody decided to stop here:\n  Level\tnumbers\tnever\t";

	@TempDir
	Path folder;
	private SmallGame game;

	@BeforeEach
	void start() throws IOException, URISyntaxException {
		game = new SmallGame(folder);
		game.readEverything();
	}

	/** The same class with a small change in its code: where it had the number one, it has the number two. */
	static byte[] changed(byte[] code) {
		ClassWriter writer = new ClassWriter(0);

		new ClassReader(code).accept(new ClassVisitor(Opcodes.ASM9, writer) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
				return new MethodVisitor(Opcodes.ASM9, super.visitMethod(access, name, descriptor, signature, exceptions)) {
					@Override
					public void visitInsn(int opcode) {
						super.visitInsn(opcode == Opcodes.ICONST_1 ? Opcodes.ICONST_2 : opcode);
					}
				};
			}
		}, 0);

		return writer.toByteArray();
	}

	private String onlyProblem() throws IOException {
		List<String> problems = game.problems();
		assertEquals(1, problems.size(), () -> String.join("\n\n", problems));
		return problems.getFirst();
	}

	@Test
	void isContentWhenEverythingHasBeenRead() throws IOException {
		assertEquals(List.of(), game.problems());
	}

	@Test
	void printsTheMissingRowAndTheWay() throws IOException {
		game.fields.removeIf(row -> row.contains("Lambda\truns\t"));
		String problem = onlyProblem();

		assertTrue(problem.startsWith("no row for this (static field):\n  Lambda\truns\t?\t?\t"), problem);
		assertTrue(problem.endsWith("one way there: Level.tick\n    > Lambda.tick\n    > Lambda.lambda$tick$0"), problem);
	}

	@Test
	void noticesThatTheCodeHasChanged() throws IOException {
		game.classes.computeIfPresent("StaticField", (name, code) -> changed(code));
		String problem = onlyProblem();

		assertTrue(problem.startsWith("this has changed since somebody read it on "), problem);
		assertTrue(problem.contains("\n  StaticField\ttotal\tharmless\tThis is only a test.\t"), problem);
	}

	/** The mixin library gives its methods another name in every run. */
	@Test
	void doesNotMindOtherNamesFromTheMixinLibrary() throws IOException {
		game.classes.computeIfPresent("MixinHandler",
				(name, code) -> new String(code, StandardCharsets.ISO_8859_1).replace("zza000", "bcd123").getBytes(StandardCharsets.ISO_8859_1));

		assertEquals(List.of(), game.problems());
	}

	@Test
	void noticesThatARowIsNoLongerNeeded() throws IOException {
		game.classes.remove("StaticField");

		assertTrue(onlyProblem().startsWith("no turn changes this any more, so the row can go:\n  StaticField\ttotal\t"));
	}

	/** That search also finds what the code of a turn does not change itself, such as the view that a collection makes of itself. */
	@Test
	void keepsARowForTheSearchForRaces() throws IOException {
		game.classes.remove("StaticField");
		game.fields.replaceAll(row -> row.contains("StaticField\ttotal\t") ? row.substring(0, row.lastIndexOf('\t') + 1) + Table.RACES : row);

		assertEquals(List.of(), game.problems());
	}

	@Test
	void refusesATreatmentThatNobodyHasExplained() throws IOException {
		game.treat("StaticField", "total", "fine");

		assertTrue(game.problems().getFirst().startsWith("this row needs a class, a field, a treatment that docs/testing.md names"));
	}

	@Test
	void noticesThatOtherCodeCallsWhatIsNotRead() throws IOException {
		game.fields.removeIf(row -> row.contains("Level\tnumbers\t"));
		game.stops.add("~Level\tnumbers\tnever\tThis is only a test.\t\t?");
		game.readEverything();
		assertEquals(List.of(), game.problems());

		game.classes.put("NewCreature", getClass().getResourceAsStream("CheckTest$NewCreature.class").readAllBytes());
		assertTrue(onlyProblem().startsWith(CALLERS));
		game.classes.remove("NewCreature");
		game.classes.computeIfPresent("ArrayBehindMethod", (name, code) -> changed(code));
		assertTrue(onlyProblem().startsWith(CALLERS));

		game.stops.set(0, "~Level\tnumbers\tnever\tThis is true for everybody.\t\t-");
		assertEquals(List.of(), game.problems());
	}
}
