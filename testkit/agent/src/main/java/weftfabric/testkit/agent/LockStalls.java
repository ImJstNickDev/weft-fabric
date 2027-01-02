/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Calls {@link Stall#beforeLock} before every lock that the game and the mods take. This sees the final classes, so also the
 * locks that the engine adds to methods of the game.
 */
final class LockStalls implements ClassFileTransformer, Opcodes {
	private static final int API = ASM9;
	private static final String LOCKS = "java/util/concurrent/locks/";
	/** What the real method is called if the method with its name has to do something before the lock. */
	static final String LOCKED = "$weft$locked";

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
		if (!Patches.isOfTheGame(name)) return null;

		try {
			ClassReader reader = new ClassReader(bytes);
			ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
			Locks locks = new Locks(writer, name);
			reader.accept(locks, 0);
			return locks.found ? writer.toByteArray() : null;
		} catch (Throwable problem) {
			throw Patches.fail(name, problem);
		}
	}

	private static final class Locks extends ClassVisitor {
		private final String owner;
		private boolean found;

		private Locks(ClassVisitor next, String owner) {
			super(API, next);
			this.owner = owner;
		}

		@Override
		public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
			boolean isLocked = (access & ACC_SYNCHRONIZED) != 0 && (access & ACC_NATIVE) == 0;
			if (isLocked) callBehindSleep(access, name, descriptor, signature, exceptions);

			int own = isLocked ? access & ~(ACC_PUBLIC | ACC_PROTECTED | ACC_FINAL) | ACC_PRIVATE | ACC_SYNTHETIC : access;
			return new MethodVisitor(API, super.visitMethod(own, isLocked ? name + LOCKED : name, descriptor, signature, exceptions)) {
				@Override
				public void visitInsn(int opcode) {
					if (opcode == MONITORENTER) sleep(this.mv);
					super.visitInsn(opcode);
				}

				@Override
				public void visitMethodInsn(int opcode, String callOwner, String callName, String callDescriptor, boolean isInterface) {
					if (callOwner.startsWith(LOCKS) && callName.equals("lock") && callDescriptor.equals("()V")) sleep(this.mv);
					super.visitMethodInsn(opcode, callOwner, callName, callDescriptor, isInterface);
				}
			};
		}

		/** The JVM takes the lock of a method before its first instruction, so the sleep needs a method of its own around it. */
		private void callBehindSleep(int access, String name, String descriptor, String signature, String[] exceptions) {
			MethodVisitor code = super.visitMethod(access & ~ACC_SYNCHRONIZED, name, descriptor, signature, exceptions);
			code.visitCode();
			sleep(code);
			int place = 0;
			if ((access & ACC_STATIC) == 0) code.visitVarInsn(ALOAD, place++);

			for (Type argument : Type.getArgumentTypes(descriptor)) {
				code.visitVarInsn(argument.getOpcode(ILOAD), place);
				place += argument.getSize();
			}

			code.visitMethodInsn((access & ACC_STATIC) == 0 ? INVOKESPECIAL : INVOKESTATIC, owner, name + LOCKED, descriptor, false);
			code.visitInsn(Type.getReturnType(descriptor).getOpcode(IRETURN));
			code.visitMaxs(0, 0);
			code.visitEnd();
		}

		private void sleep(MethodVisitor code) {
			code.visitMethodInsn(INVOKESTATIC, "weftfabric/testkit/agent/Stall", "beforeLock", "()V", false);
			found = true;
		}
	}
}
