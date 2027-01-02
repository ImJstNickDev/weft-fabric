/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.InsnNode;

public class FinalPassTest {
	/** Its method creates one of two classes and calls a method of their parent, so its frame needs their common superclass. */
	private static byte[] classWithFrames() {
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_FRAMES) {
			@Override
			protected String getCommonSuperClass(String first, String second) {
				return "Parent";
			}
		};
		writer.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, "Chooser", null, "java/lang/Object", null);
		MethodVisitor method = writer.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, "choose", "(Z)LParent;", null, null);
		Label other = new Label(), end = new Label();
		method.visitVarInsn(Opcodes.ILOAD, 0);
		method.visitJumpInsn(Opcodes.IFEQ, other);
		method.visitTypeInsn(Opcodes.NEW, "Left");
		method.visitInsn(Opcodes.DUP);
		method.visitMethodInsn(Opcodes.INVOKESPECIAL, "Left", "<init>", "()V", false);
		method.visitJumpInsn(Opcodes.GOTO, end);
		method.visitLabel(other);
		method.visitTypeInsn(Opcodes.NEW, "Right");
		method.visitInsn(Opcodes.DUP);
		method.visitMethodInsn(Opcodes.INVOKESPECIAL, "Right", "<init>", "()V", false);
		method.visitLabel(end);
		method.visitInsn(Opcodes.ARETURN);
		method.visitMaxs(0, 0);
		writer.visitEnd();
		return writer.toByteArray();
	}

	private static byte[] classWithConstructor(String name, String parent) {
		TestClass ret = new TestClass(name, parent);
		MethodVisitor method = ret.node.visitMethod(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
		method.visitVarInsn(Opcodes.ALOAD, 0);
		method.visitMethodInsn(Opcodes.INVOKESPECIAL, parent, "<init>", "()V", false);
		method.visitInsn(Opcodes.RETURN);
		return ret.bytes();
	}

	@Test
	public void keepsTheFramesValid() throws Exception {
		byte[] changed = FinalPass.run(classWithFrames(), node -> {
			node.methods.forEach(method -> method.instructions.insert(new InsnNode(Opcodes.NOP)));
			return true;
		});
		assertEquals(Opcodes.NOP, ModMixin.parse(new ClassReader(changed)).methods.get(0).instructions.getFirst().getOpcode());

		Map<String, byte[]> classes = Map.of("Chooser", changed, "Parent", classWithConstructor("Parent", "java/lang/Object"), "Left", classWithConstructor("Left", "Parent"), "Right", classWithConstructor("Right", "Parent"));
		Class<?> chooser = GateTest.loader(classes).loadClass("Chooser");
		assertEquals("Right", chooser.getMethod("choose", boolean.class).invoke(null, false).getClass().getName());
	}

	@Test
	public void leavesAClassAloneIfNothingChanges() {
		byte[] bytes = classWithFrames();
		assertSame(bytes, FinalPass.run(bytes, node -> false));
	}
}
