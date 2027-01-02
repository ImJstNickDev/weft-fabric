/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.runtime.areas;

import java.io.IOException;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

import io.netty.channel.ChannelFutureListener;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.world.level.Level;

/**
 * Methods of the game with the change that the loader makes in them when the server starts. In a unit test there are no mixins
 * and no final pass, so a copy of the real code gets the same change here.
 */
final class FinalCode {
	private static final String ACCESS = Type.getInternalName(Access.class);

	private FinalCode() { }

	/** One call in the code of the game. */
	private interface Change {
		void write(MethodVisitor code, Runnable call);
	}

	/** A method of the level in which {@code Thread.currentThread()} is a question to {@link Access#asking}. */
	static MethodHandle askingWho(String name, Class<?>... parameters) {
		return copy(Level.class, name, parameters, "currentThread", (code, call) -> {
			code.visitVarInsn(Opcodes.ALOAD, 0);
			code.visitMethodInsn(Opcodes.INVOKESTATIC, ACCESS, "asking", Type.getMethodDescriptor(Type.getType(Thread.class), Type.getType(Level.class)), false);
		});
	}

	/** {@code send} of a player, for which an area thread is as good as the server thread. */
	static MethodHandle sending() {
		return copy(ServerCommonPacketListenerImpl.class, "send", new Class<?>[] {Packet.class, ChannelFutureListener.class}, "isSameThread", (code, call) -> {
			call.run();
			code.visitMethodInsn(Opcodes.INVOKESTATIC, ACCESS, "isArea", "()Z", false);
			code.visitInsn(Opcodes.IOR);
		});
	}

	/** A static method with the object as its first parameter. */
	private static MethodHandle copy(Class<?> owner, String name, Class<?>[] parameters, String called, Change change) {
		try {
			MethodType type = MethodType.methodType(owner.getDeclaredMethod(name, parameters).getReturnType(), parameters);
			String desc = type.toMethodDescriptorString();
			MethodType copied = type.insertParameterTypes(0, owner);
			int[] changes = new int[1];

			ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
			writer.visit(Opcodes.V21, Opcodes.ACC_SUPER, Type.getInternalName(owner) + "Copy", null, "java/lang/Object", null);

			new ClassReader(owner.getName()).accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String itsName, String itsDesc, String signature, String[] exceptions) {
					if (!itsName.equals(name) || !itsDesc.equals(desc)) return null;

					return new MethodVisitor(Opcodes.ASM9, writer.visitMethod(Opcodes.ACC_STATIC, name, copied.toMethodDescriptorString(), null, null)) {
						@Override
						public void visitMethodInsn(int opcode, String callOwner, String callName, String callDesc, boolean isInterface) {
							Runnable call = () -> super.visitMethodInsn(opcode, callOwner, callName, callDesc, isInterface);

							if (callName.equals(called)) {
								changes[0]++;
								change.write(mv, call);
							} else {
								call.run();
							}
						}
					};
				}
			}, ClassReader.SKIP_DEBUG);

			if (changes[0] != 1) throw new IllegalStateException(name + " calls " + called + " " + changes[0] + " times");
			MethodHandles.Lookup game = MethodHandles.privateLookupIn(owner, MethodHandles.lookup());
			MethodHandles.Lookup copy = game.defineHiddenClass(writer.toByteArray(), true, MethodHandles.Lookup.ClassOption.NESTMATE);
			return copy.findStatic(copy.lookupClass(), name, copied);
		} catch (IOException | ReflectiveOperationException e) {
			throw new LinkageError(owner + "." + name, e);
		}
	}
}
