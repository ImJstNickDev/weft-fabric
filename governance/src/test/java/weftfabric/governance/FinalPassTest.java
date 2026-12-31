/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

public class FinalPassTest {
	private static FinalPass pass(String target, boolean changes) {
		return new FinalPass() {
			@Override
			public Set<String> targets() {
				return Set.of(target);
			}

			@Override
			public boolean apply(ClassNode node) {
				for (MethodNode method : node.methods) method.instructions.insert(new InsnNode(Opcodes.NOP));
				return changes;
			}
		};
	}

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
		Map<String, byte[]> classes = new HashMap<>(Map.of("Parent", classWithConstructor("Parent", "java/lang/Object"), "Left", classWithConstructor("Left", "Parent"), "Right", classWithConstructor("Right", "Parent")));
		GovernanceTest.startMixin(name -> classes.get(name.replace('/', '.')));

		byte[] changed = FinalPass.run(List.of(pass("Chooser", true)), this, "Chooser", classWithFrames());
		ClassNode node = ModMixin.parse(new ClassReader(changed));
		assertEquals(Opcodes.NOP, node.methods.get(0).instructions.getFirst().getOpcode());

		classes.put("Chooser", changed);
		Class<?> chooser = GateTest.loader(classes).loadClass("Chooser");
		assertEquals("Right", chooser.getMethod("choose", boolean.class).invoke(null, false).getClass().getName());
	}

	@Test
	public void leavesOtherClassesAlone() {
		byte[] bytes = classWithFrames();
		assertSame(bytes, FinalPass.run(List.of(pass("Other", true)), this, "Chooser", bytes));
		assertSame(bytes, FinalPass.run(List.of(pass("Chooser", false)), this, "Chooser", bytes));
	}
}
