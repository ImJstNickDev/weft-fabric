/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.io.IOException;
import java.util.function.Consumer;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

public class CodeHashTest {
	private static String hash(byte[] bytes) {
		ClassNode node = ModMixin.parse(new ClassReader(bytes));
		return new CodeHash(node, method(node, "onTick"), "").digits();
	}

	private static MethodNode method(ClassNode node, String name) {
		return node.methods.stream().filter(method -> method.name.startsWith(name)).findFirst().orElseThrow();
	}

	private static byte[] change(Consumer<ClassNode> change) throws IOException {
		ClassNode node = new ClassNode();
		new ClassReader(InventoryTest.sample()).accept(node, 0);
		change.accept(node);
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		return writer.toByteArray();
	}

	@Test
	public void ignoresWhatOnlyLooksDifferent() throws IOException {
		String original = hash(InventoryTest.sample());
		ClassReader reader = new ClassReader(InventoryTest.sample());

		ClassWriter otherConstantPool = new ClassWriter(0);
		for (int i = 0; i < 300; i++) otherConstantPool.newConst("constant " + i);
		reader.accept(otherConstantPool, 0);
		assertEquals(original, hash(otherConstantPool.toByteArray()));

		ClassWriter withoutDebug = new ClassWriter(0);
		reader.accept(withoutDebug, ClassReader.SKIP_DEBUG);
		assertEquals(original, hash(withoutDebug.toByteArray()));

		ClassWriter otherLambda = new ClassWriter(0);
		reader.accept(new ClassRemapper(otherLambda, new Remapper(Opcodes.ASM9) {
			@Override
			public String mapMethodName(String owner, String name, String descriptor) {
				return name.startsWith("lambda") ? "lambda$onTick$7" : name;
			}
		}), 0);
		assertNotEquals(method(ModMixin.parse(reader), "lambda").name, method(ModMixin.parse(new ClassReader(otherLambda.toByteArray())), "lambda").name);
		assertEquals(original, hash(otherLambda.toByteArray()));
	}

	@Test
	public void noticesChangedCode() throws IOException {
		String original = hash(InventoryTest.sample());

		for (String name : new String[]{"onTick", "count", "lambda"}) {
			assertNotEquals(original, hash(change(node -> method(node, name).instructions.insert(new InsnNode(Opcodes.NOP)))), name);
		}

		assertEquals(original, hash(change(node -> method(node, "grow").instructions.insert(new InsnNode(Opcodes.NOP)))));
	}

	@Test
	public void countsTheContext() throws IOException {
		ClassNode node = ModMixin.parse(new ClassReader(InventoryTest.sample()));
		assertNotEquals(new CodeHash(node, method(node, "onTick"), "a").digits(), new CodeHash(node, method(node, "onTick"), "b").digits());
	}
}
