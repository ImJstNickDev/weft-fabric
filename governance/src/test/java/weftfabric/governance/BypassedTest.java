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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;

public class BypassedTest {
	private static final int PUBLIC = Opcodes.ACC_PUBLIC, PRIVATE = Opcodes.ACC_PRIVATE, STATIC = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;

	private static final ClassFiles.Source GAME = TestClass.source(
			new TestClass("Ticking", "java/lang/Object").method(PUBLIC | Opcodes.ACC_ABSTRACT, "tick").asInterface(),
			new TestClass("Block", "java/lang/Object").method(PUBLIC, "tick", "Block.hidden", "Block.shown", "lambda Block.lambda$tick$0", "Block$Part.hidden", "Other.hidden")
					.method(PRIVATE, "hidden", "Block.hiddenToo").method(PRIVATE, "hiddenToo", "Block.hidden").method(PUBLIC, "shown").method(PRIVATE | Opcodes.ACC_SYNTHETIC, "lambda$tick$0")
					.method(STATIC, "count").method(PUBLIC | Opcodes.ACC_BRIDGE, "bridge", "Block.behindBridge").method(PUBLIC, "behindBridge"),
			new TestClass("Block$Part", "java/lang/Object").method(PRIVATE, "hidden"),
			new TestClass("Other", "java/lang/Object").method(PRIVATE, "hidden"),
			new TestClass("Hopper", "Block").method(PUBLIC, "tick").method(PUBLIC, "behindBridge"),
			new TestClass("Minecart", "java/lang/Object", "Ticking").method(PUBLIC, "tick"),
			new TestClass("KnowsNoInterface", "java/lang/Object").method(PUBLIC, "tick"));

	private static final ModMixin INVOKER = TestClass.mixin("our.BlockInvoker", "Block",
			new ModMixin.Change("callHidden", "()V", "@Invoker(\"hidden\")", List.of(), 1, List.of(), "0123456789abcdef"));

	private static Bypassed search(String call, ModMixin... mixins) {
		return Bypassed.find(new TestClass("Skipped", "java/lang/Object").method(STATIC, "methods", call).node, new ClassFiles(GAME), List.of(INVOKER), List.of(mixins));
	}

	private static List<String> conflicts(String call, ModMixin... mixins) {
		return search(call, mixins).conflicts().stream().map(conflict -> conflict.mixin().name() + " " + conflict.method()).toList();
	}

	@Test
	public void findsHandlersInTheMethodAndInWhatItHides() {
		assertEquals(List.of("a Block.tick()V"), conflicts("Block.tick", TestClass.mixin("a", "Block", "x", "tick()V")));
		assertEquals(List.of("a Block.tick()V"), conflicts("Block.tick", TestClass.mixin("a", "Block", "x", "tick")));
		assertEquals(List.of("a Block.hiddenToo()V"), conflicts("Block.tick", TestClass.mixin("a", "Block", "x", "hiddenToo")));
		assertEquals(List.of("a Block.lambda$tick$0()V"), conflicts("Block.tick", TestClass.mixin("a", "Block", "x", "lambda$tick$0")));
		assertEquals(List.of("a Block$Part.hidden()V"), conflicts("Block.tick", TestClass.mixin("a", "Block$Part", "x", "hidden")));
		assertEquals(List.of("a Block.behindBridge()V"), conflicts("Block.bridge", TestClass.mixin("a", "Block", "x", "behindBridge")));
		assertEquals(List.of("a Hopper.behindBridge()V"), conflicts("Block.bridge", TestClass.mixin("a", "Hopper", "x", "behindBridge")));
	}

	@Test
	public void ignoresWhatIsStillCalled() {
		assertEquals(List.of(), conflicts("Block.tick", TestClass.mixin("a", "Block", "x", "shown", "count", "tick(I)V")));
		assertEquals(List.of(), conflicts("Block.tick", TestClass.mixin("a", "Other", "x", "hidden", "tick")));
	}

	@Test
	public void findsHandlersInEveryClassWhereTheCallCanEnd() {
		ModMixin base = TestClass.mixin("base", "Block", "x", "tick"), child = TestClass.mixin("child", "Hopper", "x", "tick");
		assertEquals(List.of("base Block.tick()V", "child Hopper.tick()V"), conflicts("Block.tick", base, child).stream().sorted().toList());
		assertEquals(List.of("child Hopper.tick()V"), conflicts("Hopper.tick", base, child));
		assertEquals(List.of("base Block.count()V"), conflicts("Hopper.count", TestClass.mixin("base", "Block", "x", "count")));

		ModMixin direct = TestClass.mixin("direct", "Minecart", "x", "tick"), indirect = TestClass.mixin("indirect", "KnowsNoInterface", "x", "tick");
		assertEquals(List.of("direct Minecart.tick()V", "indirect KnowsNoInterface.tick()V"), conflicts("Ticking.tick", direct, indirect).stream().sorted().toList());
	}

	/** The compiler writes the class around the call as the owner, although a superclass has the method. */
	@Test
	public void findsCallsOfProtectedMethods() {
		TestClass block = new TestClass("SkippedBlock", "Block").method(PUBLIC, "methods", "SkippedBlock.tick", "lambda SkippedBlock.lambda$methods$0").method(PRIVATE, "lambda$methods$0", "Block.shown");
		TestClass cart = new TestClass("SkippedBlock$Cart", "Minecart").method(PUBLIC, "methods", "SkippedBlock$Cart.tick");
		block.node.visitNestMember(cart.node.name);

		ClassFiles.Source ours = TestClass.source(block, cart);
		ClassFiles files = new ClassFiles(name -> ours.read(name) == null ? GAME.read(name) : ours.read(name));
		List<ModMixin> mixins = List.of(TestClass.mixin("a", "Block", "x", "tick"), TestClass.mixin("b", "Hopper", "x", "tick"), TestClass.mixin("c", "Minecart", "x", "tick"),
				TestClass.mixin("d", "Block", "x", "shown"), TestClass.mixin("e", "Other", "x", "@Library:Handler"));

		assertEquals(List.of("a Block.tick()V", "b Hopper.tick()V", "c Minecart.tick()V", "d Block.shown()V"),
				Bypassed.find(block.node, files, List.of(), mixins).conflicts().stream().map(conflict -> conflict.mixin().name() + " " + conflict.method()).sorted().toList());
	}

	@Test
	public void looksBehindAnInvokerOfOurs() {
		assertEquals(List.of("a Block.hidden()V"), conflicts("our/BlockInvoker.callHidden", TestClass.mixin("a", "Block", "x", "hidden")));
		assertEquals(List.of("a Block.hiddenToo()V"), conflicts("our/BlockInvoker.callHidden", TestClass.mixin("a", "Block", "x", "hiddenToo")));
	}

	/** In the running game the name comes from the refmap, which adds the types and sometimes the class. */
	@ParameterizedTest
	@ValueSource(strings = {"hidden", "hidden()V", "LBlock;hidden()V"})
	public void understandsTheNamesOfTheRunningGame(String name) {
		ModMixin invoker = TestClass.mixin("our.BlockInvoker", "Block", new ModMixin.Change("callHidden", "()V", "@Invoker(\"" + name + "\")", List.of(), 1, List.of(), "0"));
		Bypassed found = Bypassed.find(new TestClass("Skipped", "java/lang/Object").method(STATIC, "methods", "our/BlockInvoker.callHidden").node, new ClassFiles(GAME),
				List.of(invoker), List.of(TestClass.mixin("a", "Block", "x", "hidden")));

		assertEquals(List.of("Block.hidden()V", "Block.hiddenToo()V"), found.methods().stream().map(Member::toString).toList());
		assertEquals(1, found.conflicts().size());
	}

	/** Otherwise nobody would notice that nothing is checked. */
	@Test
	public void refusesACallOfOurOwnThatLeadsNowhere() {
		assertThrows(IllegalArgumentException.class, () -> conflicts("our/BlockInvoker.callOther"));

		ModMixin renamed = TestClass.mixin("our.BlockInvoker", "Block", new ModMixin.Change("callHidden", "()V", "@Invoker(\"renamed()V\")", List.of(), 1, List.of(), "0"));
		assertThrows(IllegalArgumentException.class, () -> Bypassed.find(new TestClass("Skipped", "java/lang/Object").method(STATIC, "methods", "our/BlockInvoker.callHidden").node,
				new ClassFiles(GAME), List.of(renamed), List.of()));
	}

	@Test
	public void findsMethodsThatAMixinReplacesOrAdds() {
		ModMixin.Change added = new ModMixin.Change("shown", "()V", null, List.of(), 1, List.of(), "0");
		assertEquals(List.of("a Hopper.shown()V"), conflicts("Block.shown", TestClass.mixin("a", "Hopper", added)));
		assertEquals(List.of("a Hopper.shown()V"), conflicts("Hopper.shown", TestClass.mixin("a", "Hopper", added)));
		assertEquals(List.of(), conflicts("Block.tick", TestClass.mixin("a", "Hopper", added)));
	}

	@Test
	public void findsHandlersInAMethodThatOneOfOursReplaces() {
		ModMixin[] others = {TestClass.mixin("a", "Block", "x", "tick"), TestClass.mixin("b", "Block", "x", "hidden"), TestClass.mixin("c", "Block", "x", "shown"), TestClass.mixin("d", "Hopper", "x", "tick")};
		List<String> found = List.of("a Block.tick()V", "b Block.hidden()V");
		ClassNode list = new TestClass("Skipped", "java/lang/Object").method(STATIC, "methods", "Other.hidden").node;
		String wraps = "@WrapMethod(method = \"tick\")", cancels = "@Inject(method = \"tick\", at = @At(\"HEAD\"), cancellable = true)", looks = "@Inject(method = \"tick\", at = @At(\"HEAD\"))";

		assertEquals(found, replaced(list, cancels, others));
		assertEquals(found, replaced(null, cancels, others));
		assertEquals(found, replaced(list, wraps, others));
		assertEquals(List.of(), replaced(null, wraps, others)); // only measures
		assertEquals(List.of(), replaced(list, looks, others));
	}

	private static List<String> replaced(ClassNode list, String annotation, ModMixin... others) {
		ModMixin.Change handler = new ModMixin.Change("ours", "()V", annotation, List.of(ModMixin.Selector.of("tick", Map.of())), 1, List.of(), "0");
		ModMixin ours = TestClass.mixin("ours", "Block", handler), elsewhere = TestClass.mixin("elsewhere", "NoSuchClass", handler);
		return Bypassed.find(list, new ClassFiles(GAME), List.of(ours, elsewhere), List.of(others)).conflicts().stream().map(conflict -> conflict.mixin().name() + " " + conflict.method()).sorted().toList();
	}

	@Test
	public void followsWhatAHandlerCalls() {
		ModMixin.Change handler = new ModMixin.Change("x", "()V", "@Inject", List.of(ModMixin.Selector.of("tick", Map.of())), 1, List.of("helper()V"), "0");
		assertEquals(List.of("a Block.tick()V", "b Block.helper()V"), conflicts("Block.tick", TestClass.mixin("a", "Block", handler), TestClass.mixin("b", "Block", "x", "helper")));
	}

	@Test
	public void takesUnknownSelectorsAsAnyMethod() {
		ModMixin.Change handler = new ModMixin.Change("x", "()V", "@Inject", List.of(ModMixin.Selector.of("@Library:Handler(name = \"y\")", Map.of())), 1, List.of(), "0");
		assertEquals(List.of("a Block.shown()V"), conflicts("Block.shown", TestClass.mixin("a", "Block", handler)));
	}

	@Test
	public void namesTheLineThatAllowsAHandler() {
		assertEquals("feature mod a#x 0123456789abcdef", search("Block.shown", TestClass.mixin("a", "Block", "x", "shown")).conflicts().get(0).key("feature"));
	}

	@Test
	public void needsAListWithSomethingInIt() {
		assertThrows(IllegalArgumentException.class, () -> Bypassed.find(new TestClass("Skipped", "java/lang/Object").node, new ClassFiles(GAME), List.of(), List.of()));
	}
}
