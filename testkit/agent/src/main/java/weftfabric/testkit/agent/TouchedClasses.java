/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.ClassFileTransformer;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodTooLargeException;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TryCatchBlockNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/**
 * Tells {@link Touch} about every use of a field that can change, in the final classes of the game and of all mods.
 *
 * <p>Next to each such field comes another one for its mark, and two small methods that look at the mark before a use. A field with an
 * array counts as changed as soon as something in the array changes. Fields that are final or volatile need no mark.
 * Classes of fastutil are collections, see {@link TouchedCollections}.
 */
final class TouchedClasses implements ClassFileTransformer, Opcodes {
	/** The start of every name that we add. */
	static final String OURS = "weft$touch$";
	private static final String READ = OURS + "read$", WRITE = OURS + "write$", MARK = OURS + "mark$";
	static final String TOUCH = "weftfabric/testkit/agent/Touch";
	/** The fields of the engine have their own proof, but a lock that it takes around code of the game counts. */
	private static final String ENGINE = "weftfabric/runtime/areas/";
	/** What no turn changes. Everything here would only cost time. Our own jar renames the whole name of ASM. */
	private static final List<String> NOT_WATCHED = List.of(ENGINE, "net/fabricmc/loader/", "org/spongepowered/", "com/llamalad7/mixinextras/",
			"org/objectweb/", "org/gradle/", "org/junit/", "org/apache/", "org/slf4j/", "io/netty/", "kotlin/", "kotlinx/", "com/google/gson/", "com/ibm/icu/", "org/jline/", "com/mojang/datafixers/");
	private static final String COLLECTIONS = "it/unimi/dsi/fastutil/";

	private final ClassIndex index = new ClassIndex();

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
		if (type != null || loader == null || name == null || !isWatched(name) && !name.startsWith(ENGINE)) return null;

		Touch.startClass(); // the server thread may load a class in the middle of a turn

		try {
			ClassNode node = new ClassNode();
			new ClassReader(bytes).accept(node, 0);

			if (name.startsWith(ENGINE)) {
				for (MethodNode method : node.methods) watchLocks(node.name, method);
			} else if (name.startsWith(COLLECTIONS)) {
				if (!TouchedCollections.change(node)) return null;
			} else {
				index.add(node);
				change(loader, node);
			}

			return write(node);
		} catch (MethodTooLargeException e) {
			System.out.println("weft-testkit: not watched, because the code would get too long: " + name + "." + e.getMethodName());
			return writeOnlyMarks(bytes);
		} catch (Throwable problem) {
			throw Patches.fail(name, problem);
		} finally {
			Touch.endClass();
		}
	}

	/** What this class does is not seen, but others use its fields. */
	private static byte[] writeOnlyMarks(byte[] bytes) {
		ClassNode node = new ClassNode();
		new ClassReader(bytes).accept(node, 0);
		if ((node.access & ACC_INTERFACE) == 0) addMarks(node);
		return write(node);
	}

	static byte[] write(ClassNode node) {
		if (!hasFrames(node)) {
			for (MethodNode method : node.methods) {
				for (AbstractInsnNode instruction : method.instructions) {
					if (instruction instanceof FrameNode) method.instructions.remove(instruction);
				}
			}
		}

		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	/** Very old libraries have none. */
	private static boolean hasFrames(ClassNode node) {
		return (node.version & 0xFFFF) >= V1_6;
	}

	/** Whether the fields of this class have marks. */
	static boolean hasMarks(String name) {
		return isWatched(name) && !name.startsWith(COLLECTIONS);
	}

	private static boolean isWatched(String name) {
		return Patches.isOfTheGame(name) && NOT_WATCHED.stream().noneMatch(name::startsWith);
	}

	private static boolean isMarked(int access, String descriptor) {
		return (access & (ACC_VOLATILE | ACC_SYNTHETIC)) == 0 && ((access & ACC_FINAL) == 0 || descriptor.startsWith("["));
	}

	private void change(ClassLoader loader, ClassNode node) throws AnalyzerException {
		for (MethodNode method : node.methods) {
			if (method.instructions.size() == 0) continue;

			if (method.name.equals("<clinit>")) {
				watchNobody(method);
			} else {
				watchFields(loader, node, method);
				watchLocks(node.name, method);
			}
		}

		if ((node.access & ACC_INTERFACE) == 0) addMarks(node);
	}

	/** What the static part of a class does is done before anybody else sees the class. */
	private static void watchNobody(MethodNode method) {
		method.instructions.insert(call("startClass", "()V"));

		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction.getOpcode() == RETURN) method.instructions.insertBefore(instruction, call("endClass", "()V"));
		}
	}

	private void watchFields(ClassLoader loader, ClassNode node, MethodNode method) throws AnalyzerException {
		Set<AbstractInsnNode> filledLater = new HashSet<>();

		FilledArrays.find(node.name, method).forEach((instruction, reads) -> {
			for (FieldInsnNode read : reads) {
				ClassIndex.Field field = index.find(loader, read.owner, read.name, read.desc);
				if (field == null || !isMarked(field.access(), read.desc)) continue;

				if (read.getOpcode() == GETSTATIC || isOfThis(method, read)) {
					method.instructions.insertBefore(instruction, look(read, true, read.getOpcode() == GETSTATIC ? null : new VarInsnNode(ALOAD, 0)));
				} else {
					filledLater.add(read); // there nobody knows any more whose array it is
				}
			}
		});

		for (AbstractInsnNode instruction : method.instructions) {
			if (!(instruction instanceof FieldInsnNode use)) continue;
			if (method.name.equals("<init>") && use.owner.equals(node.name)) continue; // nobody else knows the new object yet

			ClassIndex.Field field = index.find(loader, use.owner, use.name, use.desc);
			if (field == null) continue;

			boolean isWrite = use.getOpcode() == PUTFIELD || use.getOpcode() == PUTSTATIC;
			if (isMarked(field.access(), use.desc)) method.instructions.insertBefore(use, lookBefore(use, isWrite || filledLater.contains(use)));

			if (isWrite && isCollection(use.desc) && (field.access() & ACC_VOLATILE) != 0) {
				method.instructions.insertBefore(use, new InsnNode(DUP));
				method.instructions.insertBefore(use, call("publish", "(Ljava/lang/Object;)V"));
			} else if (!isWrite && isCollection(use.desc)) {
				InsnList code = new InsnList();
				code.add(new InsnNode(DUP));
				code.add(new LdcInsnNode(Races.number(readable(field))));
				code.add(call("remember", "(Ljava/lang/Object;I)V"));
				method.instructions.insert(use, code);
			}
		}
	}

	private static boolean isOfThis(MethodNode method, FieldInsnNode read) {
		return (method.access & ACC_STATIC) == 0 && !method.name.equals("<init>") && read.getPrevious() instanceof VarInsnNode load && load.getOpcode() == ALOAD && load.var == 0;
	}

	/** Calls the method that looks at the mark, see {@link #addLook}. The stack stays as it is. */
	private static InsnList lookBefore(FieldInsnNode use, boolean isWrite) {
		InsnList ret = new InsnList();

		switch (use.getOpcode()) {
		case GETFIELD -> ret.add(look(use, isWrite, new InsnNode(DUP)));

		case PUTFIELD -> {
			boolean isWide = Type.getType(use.desc).getSize() == 2; // long and double take two places
			ret.add(new InsnNode(isWide ? DUP2_X1 : DUP2));
			ret.add(look(use, true, new InsnNode(isWide ? POP2 : POP)));
			if (isWide) ret.insertBefore(ret.getLast(), new InsnNode(DUP_X2));
		}

		default -> ret.add(look(use, isWrite, null));
		}

		return ret;
	}

	/** {@code object} brings the object to the top of the stack. */
	private static InsnList look(FieldInsnNode use, boolean isWrite, AbstractInsnNode object) {
		InsnList ret = new InsnList();
		if (object != null) ret.add(object);
		ret.add(new MethodInsnNode(INVOKESTATIC, use.owner, (isWrite ? WRITE : READ) + use.name, object == null ? "()V" : "(Ljava/lang/Object;)V", false));
		return ret;
	}

	private static String readable(ClassIndex.Field field) {
		return field.owner().replace('/', '.') + "." + field.name();
	}

	/** Whether what is in such a field does not know that itself. */
	private static boolean isCollection(String descriptor) {
		return descriptor.startsWith("Ljava/util/") && !descriptor.startsWith("Ljava/util/concurrent/") && !descriptor.startsWith("Ljava/util/function/")
				|| descriptor.startsWith("L" + COLLECTIONS) || descriptor.startsWith("Lcom/google/common/collect/");
	}

	/** Every lock that a method takes, from its first instruction on if it is synchronized. */
	static void watchLocks(String owner, MethodNode method) {
		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction.getOpcode() == MONITORENTER) {
				method.instructions.insertBefore(instruction, new InsnNode(DUP));
				method.instructions.insert(instruction, call("lock", "(Ljava/lang/Object;)V"));
			} else if (instruction.getOpcode() == MONITOREXIT) {
				method.instructions.insertBefore(instruction, new InsnNode(DUP));
				method.instructions.insertBefore(instruction, call("unlock", "(Ljava/lang/Object;)V"));
			} else if (instruction instanceof MethodInsnNode call && call.owner.startsWith("java/util/concurrent/locks/")) {
				if (call.name.equals("lock") && call.desc.equals("()V")) {
					method.instructions.insertBefore(call, new InsnNode(DUP));
					method.instructions.insert(call, call("lock", "(Ljava/lang/Object;)V"));
				} else if (call.name.equals("tryLock") && call.desc.equals("()Z")) {
					method.instructions.insertBefore(call, new InsnNode(DUP));
					method.instructions.insert(call, call("lockIf", "(Ljava/lang/Object;Z)Z"));
				} else if (call.name.equals("unlock") && call.desc.equals("()V")) {
					method.instructions.insertBefore(call, new InsnNode(DUP));
					method.instructions.insertBefore(call, call("unlock", "(Ljava/lang/Object;)V"));
				}
			}
		}

		if ((method.access & ACC_SYNCHRONIZED) != 0) watchWholeMethod(owner, method);
	}

	/** The JVM itself takes and returns the lock of a synchronized method. */
	private static void watchWholeMethod(String owner, MethodNode method) {
		boolean isStatic = (method.access & ACC_STATIC) != 0;
		LabelNode start = new LabelNode(), caught = new LabelNode();
		InsnList before = callWithOwner("lock", owner, isStatic);
		before.add(start);

		List<Object> locals = new ArrayList<>();
		locals.add(owner);
		locals.addAll(List.of(Type.getArgumentTypes(method.desc)));
		boolean isReached = true;

		for (AbstractInsnNode instruction : method.instructions.toArray()) {
			if (instruction instanceof FrameNode frame && !isStatic) {
				follow(locals, frame);

				// the game has code that nobody reaches, and there the JVM does not even know "this"
				if (isReached == (!locals.isEmpty() && owner.equals(locals.get(0)))) continue;

				LabelNode border = new LabelNode();
				method.instructions.insertBefore(frame, border);
				if (isReached) method.tryCatchBlocks.add(new TryCatchBlockNode(start, border, caught, null));
				start = border;
				isReached = !isReached;
			} else if (isReached && instruction.getOpcode() >= IRETURN && instruction.getOpcode() <= RETURN) {
				method.instructions.insertBefore(instruction, callWithOwner("unlock", owner, isStatic));
			}
		}

		method.instructions.insert(before);
		method.instructions.add(caught);
		Object[] known = isStatic ? new Object[0] : new Object[] {owner};
		method.instructions.add(new FrameNode(F_FULL, known.length, known, 1, new Object[] {"java/lang/Throwable"}));
		method.instructions.add(callWithOwner("unlock", owner, isStatic));
		method.instructions.add(new InsnNode(ATHROW));
		if (isReached) method.tryCatchBlocks.add(new TryCatchBlockNode(start, caught, caught, null));
	}

	/** What the local variables are from this frame on. */
	private static void follow(List<Object> locals, FrameNode frame) {
		switch (frame.type) {
		case F_NEW, F_FULL -> {
			locals.clear();
			locals.addAll(frame.local);
		}

		case F_APPEND -> locals.addAll(frame.local);
		case F_CHOP -> locals.subList(locals.size() - frame.local.size(), locals.size()).clear();
		default -> { }
		}
	}

	private static InsnList callWithOwner(String name, String owner, boolean isStatic) {
		InsnList ret = new InsnList();
		ret.add(isStatic ? new LdcInsnNode(Type.getObjectType(owner)) : new VarInsnNode(ALOAD, 0));
		ret.add(call(name, "(Ljava/lang/Object;)V"));
		return ret;
	}

	static MethodInsnNode call(String name, String descriptor) {
		return new MethodInsnNode(INVOKESTATIC, TOUCH, name, descriptor, false);
	}

	private static void addMarks(ClassNode node) {
		for (FieldNode field : List.copyOf(node.fields)) {
			if (!isMarked(field.access, field.desc)) continue;

			int number = Races.number(node.name.replace('/', '.') + "." + field.name);
			node.fields.add(new FieldNode(ACC_PRIVATE | ACC_SYNTHETIC | ACC_TRANSIENT | field.access & ACC_STATIC, MARK + field.name, "I", null, null));
			addLook(node, field, READ, number);
			addLook(node, field, WRITE, number);
		}
	}

	/**
	 * Adds the method that is called before a use of the field.
	 *
	 * <pre>{@code
	 * if (Touch.now == 0 || object == null || (object.mark & ~3) == Touch.now) return; // for a read
	 * if (Touch.now == 0 || object == null || object.mark == (Touch.now | 1)) return; // for a write
	 * object.mark = Touch.read(object.mark, object, NUMBER); // or write
	 * }</pre>
	 */
	private static void addLook(ClassNode node, FieldNode field, String kind, int number) {
		boolean isStatic = (field.access & ACC_STATIC) != 0, isRead = kind.equals(READ);
		MethodVisitor code = node.visitMethod(ACC_PUBLIC | ACC_STATIC | ACC_SYNTHETIC, kind + field.name, isStatic ? "()V" : "(Ljava/lang/Object;)V", null, null);
		Label end = new Label();
		code.visitCode();
		code.visitFieldInsn(GETSTATIC, TOUCH, "now", "I");
		code.visitJumpInsn(IFEQ, end);

		if (!isStatic) {
			code.visitVarInsn(ALOAD, 0);
			code.visitJumpInsn(IFNULL, end); // the use itself will fail
		}

		mark(code, node, field, isStatic);

		if (isRead) {
			code.visitIntInsn(BIPUSH, ~3);
			code.visitInsn(IAND);
		}

		code.visitFieldInsn(GETSTATIC, TOUCH, "now", "I");

		if (!isRead) {
			code.visitInsn(ICONST_1);
			code.visitInsn(IOR);
		}

		code.visitJumpInsn(IF_ICMPEQ, end);

		if (!isStatic) {
			code.visitVarInsn(ALOAD, 0);
			code.visitTypeInsn(CHECKCAST, node.name);
		}

		mark(code, node, field, isStatic);

		if (isStatic) {
			code.visitInsn(ACONST_NULL);
		} else {
			code.visitVarInsn(ALOAD, 0);
		}

		code.visitLdcInsn(number);
		code.visitMethodInsn(INVOKESTATIC, TOUCH, isRead ? "read" : "write", "(ILjava/lang/Object;I)I", false);
		code.visitFieldInsn(isStatic ? PUTSTATIC : PUTFIELD, node.name, MARK + field.name, "I");
		code.visitLabel(end);
		code.visitFrame(F_SAME, 0, null, 0, null);
		code.visitInsn(RETURN);
		code.visitMaxs(0, 0);
		code.visitEnd();
	}

	private static void mark(MethodVisitor code, ClassNode node, FieldNode field, boolean isStatic) {
		if (!isStatic) {
			code.visitVarInsn(ALOAD, 0);
			code.visitTypeInsn(CHECKCAST, node.name);
		}

		code.visitFieldInsn(isStatic ? GETSTATIC : GETFIELD, node.name, MARK + field.name, "I");
	}
}
