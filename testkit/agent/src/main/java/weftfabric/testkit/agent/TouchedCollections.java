/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.security.ProtectionDomain;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/**
 * Tells {@link Touch} about every use of a collection of the JDK or of fastutil. A collection counts as one thing: a method that reads one
 * of its fields asks the collection for something, and a method that writes a field or puts something into an array of it changes it.
 * Iterators and views belong to the collection that made them.
 *
 * <p>Collections for several threads are left out. Those that only put a lock around another one are searched for locks.
 */
final class TouchedCollections implements ClassFileTransformer, Opcodes {
	private static final Set<String> IN_JDK = Set.of("java/util/HashMap", "java/util/LinkedHashMap", "java/util/TreeMap", "java/util/ArrayList", "java/util/ArrayDeque",
			"java/util/LinkedList", "java/util/PriorityQueue", "java/util/IdentityHashMap", "java/util/EnumMap", "java/util/BitSet", "java/util/WeakHashMap",
			"java/util/Arrays$ArrayList");
	private static final String WITH_LOCKS = "java/util/Collections$Synchronized";

	/** Changes the classes of the JDK. They cannot get new fields or methods any more, but other code. */
	void install(Instrumentation instrumentation) throws Exception {
		instrumentation.addTransformer(this, true);

		for (String name : IN_JDK) {
			Class<?> type = Class.forName(name.replace('/', '.'));
			for (Class<?> inside : type.getDeclaredClasses()) Class.forName(inside.getName());
		}

		for (Class<?> type : java.util.Collections.class.getDeclaredClasses()) Class.forName(type.getName());

		for (Class<?> type : instrumentation.getAllLoadedClasses()) {
			if (isTarget(type.getName().replace('.', '/'))) instrumentation.retransformClasses(type);
		}
	}

	private static boolean isTarget(String name) {
		return name.startsWith(WITH_LOCKS) || IN_JDK.contains(outer(name));
	}

	/** The collection to which a class inside of it belongs. */
	private static String outer(String name) {
		int end = name.indexOf('$', name.startsWith("java/util/Arrays$") ? "java/util/Arrays$".length() : 0);
		return end < 0 ? name : name.substring(0, end);
	}

	@Override
	public byte[] transform(ClassLoader loader, String name, Class<?> type, ProtectionDomain domain, byte[] bytes) {
		if (name == null || !isTarget(name)) return null;

		try {
			ClassNode node = new ClassNode();
			new ClassReader(bytes).accept(node, 0);

			if (name.startsWith(WITH_LOCKS)) {
				node.methods.forEach(method -> TouchedClasses.watchLocks(name, method));
			} else if (!change(node)) {
				return null;
			}

			return TouchedClasses.write(node);
		} catch (Throwable problem) {
			throw Patches.fail(name, problem);
		}
	}

	/** Returns false if nothing in this class belongs to a collection. */
	static boolean change(ClassNode node) throws AnalyzerException {
		boolean ret = false;
		FieldNode way = wayToOuter(node);
		if (way == null && !isCollection(node)) return false;

		for (MethodNode method : node.methods) {
			if ((method.access & ACC_STATIC) != 0 || method.name.equals("<init>") || method.instructions.size() == 0) continue;

			ret |= change(node, method, way);
		}

		return ret;
	}

	/** The field of an iterator or a view with the collection, null for the collection itself. */
	private static FieldNode wayToOuter(ClassNode node) {
		if (!node.name.contains("$") || node.name.equals("java/util/Arrays$ArrayList")) return null;

		return node.fields.stream().filter(field -> (field.access & ACC_STATIC) == 0 && (field.name.equals("this$0") || List.of("m", "root").contains(field.name))
				&& outer(node.name).equals(outer(field.desc.substring(1, Math.max(1, field.desc.length() - 1))))).findFirst().orElse(null);
	}

	/** Nodes, and iterators that only know an array, belong to nobody that we could name. */
	private static boolean isCollection(ClassNode node) {
		return node.name.equals(outer(node.name)) && (node.access & ACC_INTERFACE) == 0;
	}

	private static boolean change(ClassNode node, MethodNode method, FieldNode way) throws AnalyzerException {
		Map<AbstractInsnNode, List<FieldInsnNode>> filled = FilledArrays.find(node.name, method);
		boolean reads = false, writes = false;

		for (AbstractInsnNode instruction : method.instructions) {
			if (filled.getOrDefault(instruction, List.of()).stream().anyMatch(use -> isInside(use, node, way)) || instruction.getOpcode() == PUTFIELD && isInside((FieldInsnNode) instruction, node, way)) {
				method.instructions.insertBefore(instruction, tell("writeCollection", node, way));
				writes = true;
			} else if (instruction.getOpcode() == GETFIELD) {
				reads |= isInside((FieldInsnNode) instruction, node, way);
			}
		}

		if (reads) method.instructions.insert(tell("readCollection", node, way));
		return reads || writes;
	}

	/** What an iterator or a view keeps for itself is no part of the collection. */
	private static boolean isInside(FieldInsnNode use, ClassNode node, FieldNode way) {
		return use.getOpcode() != GETSTATIC && (way == null || !use.owner.equals(node.name));
	}

	private static InsnList tell(String what, ClassNode node, FieldNode way) {
		InsnList ret = new InsnList();
		ret.add(new VarInsnNode(ALOAD, 0));
		if (way != null) ret.add(new FieldInsnNode(GETFIELD, node.name, way.name, way.desc));
		ret.add(TouchedClasses.call(what, "(Ljava/lang/Object;)V"));
		return ret;
	}
}
