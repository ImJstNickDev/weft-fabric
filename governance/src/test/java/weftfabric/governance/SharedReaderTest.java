/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import weftfabric.governance.SharedMember.Treatment;
import weftfabric.launch.SharedState;

public class SharedReaderTest {
	private static final ClassFiles FILES = new ClassFiles(GovernanceTest::read);

	public static class Answers {
		public static int read(Object owner) {
			return 0;
		}

		public static void check(Object owner) { }

		public static long wrongType(Object owner) {
			return 0;
		}

		static int hidden(Object owner) {
			return 0;
		}

		public int notStatic(Object owner) {
			return 0;
		}
	}

	static class HiddenAnswers {
		public static int read(Object owner) {
			return 0;
		}
	}

	private static List<SharedMember> read(Class<?> declaration, String... targets) {
		return SharedReader.read(FILES.find(Type.getInternalName(declaration)), List.of(targets), FILES);
	}

	private static String problem(Class<?> declaration, String... targets) {
		return assertThrows(IllegalArgumentException.class, () -> read(declaration, targets)).getMessage();
	}

	@Mixin(targets = "game.Level")
	abstract static class Right {
		@Shadow
		@SharedState.Context(by = Answers.class, read = "read", reads = 4)
		@SharedState.Check(by = Answers.class, method = "check", count = 2)
		private int ticks;
	}

	@Mixin(targets = "game.Level")
	abstract static class Locked {
		@Shadow
		@SharedState.Lock(handlers = 2)
		abstract int put(String name);
	}

	/** Somebody will fill it in later. */
	@Mixin(targets = "game.Level")
	abstract static class Empty { }

	@Mixin(targets = "game.Level")
	abstract static class NoShadow {
		@SharedState.Context(by = Answers.class, read = "read", reads = 1)
		private int ticks;
	}

	@Mixin(targets = "game.Level")
	abstract static class NoTreatment {
		@Shadow
		abstract int put(String name);
	}

	@Mixin(targets = "game.Level")
	abstract static class WrongType {
		@Shadow
		@SharedState.Context(by = Answers.class, read = "wrongType", reads = 1)
		private int ticks;
	}

	@Mixin(targets = "game.Level")
	abstract static class HiddenMethod {
		@Shadow
		@SharedState.Context(by = Answers.class, read = "hidden", reads = 1)
		private int ticks;
	}

	@Mixin(targets = "game.Level")
	abstract static class NotStatic {
		@Shadow
		@SharedState.Context(by = Answers.class, read = "notStatic", reads = 1)
		private int ticks;
	}

	@Mixin(targets = "game.Level")
	abstract static class HiddenClass {
		@Shadow
		@SharedState.Context(by = HiddenAnswers.class, read = "read", reads = 1)
		private int ticks;
	}

	@Test
	public void readsAllAnnotationsOfAMember() {
		Member ticks = new Member("game/Level", "ticks", "I");
		String answers = Type.getInternalName(Answers.class);
		assertEquals(List.of(
				new SharedMember(Treatment.CONTEXT, Right.class.getName(), ticks, false, 4, new Member(answers, "read", "(Ljava/lang/Object;)I"), 0, null),
				new SharedMember(Treatment.CHECK, Right.class.getName(), ticks, false, 2, new Member(answers, "check", "(Ljava/lang/Object;)V"), 0, null)), read(Right.class, "game.Level"));
		assertEquals(List.of(new SharedMember(Treatment.LOCK, Locked.class.getName(), new Member("game/Level", "put", "(Ljava/lang/String;)I"), false, 2, null, 0, null)), read(Locked.class, "game.Level"));
		assertEquals(List.of(), read(Empty.class, "game.Level"));
	}

	@Test
	public void saysWhatIsWrong() {
		assertEquals("its @Mixin has to name one class, not 2", problem(Right.class, "game.Level", "game.Other"));
		assertEquals("ticks needs @Shadow and an annotation of SharedState", problem(NoShadow.class, "game.Level"));
		assertEquals("put needs @Shadow and an annotation of SharedState", problem(NoTreatment.class, "game.Level"));

		Map<Class<?>, String> methods = Map.of(
				WrongType.class, Answers.class.getName() + ".wrongType",
				HiddenMethod.class, Answers.class.getName() + ".hidden",
				NotStatic.class, Answers.class.getName() + ".notStatic",
				HiddenClass.class, HiddenAnswers.class.getName() + ".read");
		methods.forEach((declaration, method) -> assertEquals("there is no public static method " + method + "(Lgame/Level;)I in a public class", problem(declaration, "game.Level")));
	}
}
