/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.util.Annotations;

public class FinalClassTest {
	private static final int PUBLIC = Opcodes.ACC_PUBLIC;

	private static List<String> problems(TestClass result, ModMixin mixin) {
		return new FinalClass(result.node).problems(mixin);
	}

	private static ModMixin.Change change(String name, String desc, String... methods) {
		return new ModMixin.Change(name, desc, null, List.of(methods).stream().map(method -> ModMixin.Selector.of(method, Map.of())).toList(), 1, List.of(), "0");
	}

	private static ModMixin.Change accessor(String name) {
		return new ModMixin.Change(name, "()V", "@Accessor(\"ticks\")", List.of(), 1, List.of(), "0");
	}

	private static TestClass block() {
		return new TestClass("Block", "java/lang/Object");
	}

	@Test
	public void findsCallsInPartsOfAMethod() {
		ModMixin mixin = TestClass.mixin("a", "Block", "x", "tick");
		assertEquals(List.of(), problems(block().method(PUBLIC, "tick", "Block.handler$abc000$mod$x").merged("a", "handler$abc000$mod$x"), mixin));
		assertEquals(List.of(), problems(block().method(PUBLIC, "tick", "lambda Block.lambda$tick$0").method(Opcodes.ACC_SYNTHETIC, "lambda$tick$0", "Block.wrap$abc000$mod$x").merged("a", "wrap$abc000$mod$x"), mixin));
		assertEquals(List.of(), problems(block().method(PUBLIC, "tick", "Block.other$abc000$mod$y").merged("b", "other$abc000$mod$y", "Block.wrap$abc000$mod$x").merged("a", "wrap$abc000$mod$x"), mixin));
		assertEquals(List.of("a#x was not injected into tick of Block"), problems(block().method(PUBLIC, "tick", "Block.stop").method(PUBLIC, "stop", "Block.handler$abc000$mod$x").merged("a", "handler$abc000$mod$x"), mixin));
	}

	@Test
	public void wantsEveryMethodAndAllPlaces() {
		TestClass once = block().method(PUBLIC, "tick", "Block.handler$abc000$mod$x").method(PUBLIC, "stop").merged("a", "handler$abc000$mod$x");
		assertEquals(List.of("a#x was not injected into stop of Block"), problems(once, TestClass.mixin("a", "Block", "x", "tick", "stop")));

		ModMixin.Change twice = new ModMixin.Change("x", "()V", "@Inject", change("x", "()V", "tick").selectors(), 2, List.of(), "0");
		assertEquals(List.of("a#x was injected in 1 instead of 2 places of Block"), problems(once, TestClass.mixin("a", "Block", twice)));
	}

	@Test
	public void tellsHandlersWithTheSameNameApart() {
		TestClass result = block().method(PUBLIC, "tick").merged("a", "handler$abc000$mod$x").merged("a", "handler$abc001$mod$x");
		MethodNode other = result.node.methods.get(2);
		other.desc = "(I)V";
		result.node.methods.get(0).instructions.insert(new MethodInsnNode(Opcodes.INVOKESTATIC, "Block", other.name, other.desc));
		assertEquals(List.of("a#x was not injected into tick of Block"), problems(result, TestClass.mixin("a", "Block", change("x", "()V", "tick"), change("x", "(I)V", "tick"))));
	}

	@Test
	public void noticesAnAddedMethodThatAnotherModReplaced() {
		ModMixin mixin = TestClass.mixin("a", "Block", change("added", "()V"), change("alsoAdded", "()V"));
		assertEquals(List.of(), problems(block().merged("a", "added").merged("a", "alsoAdded"), mixin));
		assertEquals(List.of("a#added was not applied to Block"), problems(block().merged("b", "added").merged("a", "alsoAdded"), mixin));
		assertEquals(List.of("a was not applied to Block"), problems(block().merged("b", "added").merged("b", "alsoAdded"), mixin));
	}

	@Test
	public void acceptsAnAccessorThatTwoModsShare() {
		ModMixin mixin = new ModMixin("mod", "mod.mixins.json", "mod.BlockAccessor", "accessor", List.of("Block"), 1000, List.of(), List.of(), List.of(accessor("getTicks")));
		TestClass result = new TestClass("Block", "java/lang/Object", "mod/BlockAccessor").merged("other", "getTicks");
		assertEquals(List.of("mod.BlockAccessor#getTicks was not applied to Block"), problems(result, mixin));

		MethodNode shared = result.node.methods.get(0);
		Annotations.setVisible(shared, Accessor.class, "value", "ticks");
		assertEquals(List.of(), problems(result, mixin));

		shared.name = "other$getTicks";
		assertEquals(List.of("mod.BlockAccessor#getTicks was not applied to Block"), problems(result, mixin));
		result.node.interfaces.clear();
		assertEquals(List.of("mod.BlockAccessor was not applied to Block"), problems(result, mixin));
	}

	@Test
	public void acceptsABridgeThatManyModsBring() {
		TestClass result = block().method(PUBLIC | Opcodes.ACC_BRIDGE, "get").merged("a", "x");
		assertEquals(List.of(), problems(result, TestClass.mixin("a", "Block", change("x", "()V"), change("get", "()V"))));
	}

	@Test
	public void knowsTheNewNameAfterAClash() {
		TestClass result = block().merged("a", "md123456$mod$count$0").merged("a", "getTicks$mod_$md$123456$1").merged("a", "mod$run");
		assertEquals(List.of(), problems(result, TestClass.mixin("a", "Block", change("mod_count", "()V"), accessor("getTicks"), change("mod$run", "()V"))));
		assertEquals(List.of("a#coun was not applied to Block"), problems(result, TestClass.mixin("a", "Block", change("coun", "()V"))));
	}
}
