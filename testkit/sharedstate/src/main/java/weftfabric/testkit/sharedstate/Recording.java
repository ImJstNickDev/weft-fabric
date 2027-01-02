/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.AnalyzerException;

/** All classes of the game and the mods as they were loaded, and how they are related. */
final class Recording {
	private static final Set<String> NOTHING_TO_CALL = Set.of("java/lang/Object", "java/lang/Record", "java/lang/Enum", "java/io/Serializable", "java/lang/Cloneable");

	private final Map<String, ClassInfo> classes = new HashMap<>();
	private final Map<String, List<ClassInfo>> below = new HashMap<>();
	private final LibraryClasses libraries;

	/** Reads what the class recorder of testkit/badmods wrote: name, length and bytes of each class. */
	static Recording read(DataInputStream file, Set<String> leftOut) throws IOException {
		Map<String, byte[]> code = new HashMap<>();
		Map<String, byte[]> libraries = new HashMap<>();

		while (true) {
			String name;

			try {
				name = file.readUTF();
			} catch (EOFException end) {
				break;
			}

			byte[] bytes = new byte[file.readInt()];
			file.readFully(bytes);
			if (leftOut.stream().noneMatch(name::startsWith)) (Libraries.isLibrary(name) ? libraries : code).put(name, bytes);
		}

		return new Recording(code.values(), libraries);
	}

	/** {@code libraries} has the classes of libraries by name, apart from those of the JDK. */
	Recording(Collection<byte[]> code, Map<String, byte[]> libraries) {
		this.libraries = new LibraryClasses(libraries);

		for (ClassInfo info : code.parallelStream().map(Recording::parse).toList()) {
			classes.put(info.name, info);
		}

		for (ClassInfo info : classes.values()) {
			for (String above : info.above()) below.computeIfAbsent(above, key -> new ArrayList<>(1)).add(info);
		}
	}

	private static ClassInfo parse(byte[] code) {
		ClassNode node = new ClassNode();
		new ClassReader(code).accept(node, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		ClassInfo info = new ClassInfo(node.name, node.superName, node.interfaces, node.access, code);

		for (FieldNode field : node.fields) {
			info.fields.put(field.name, new FieldInfo(info, field.name, field.desc, field.signature, field.access));
		}

		for (MethodNode method : node.methods) {
			try {
				Body body = BodyReader.read(node.name, method);
				info.methods.put(method.name + method.desc, new MethodInfo(info, method.name, method.desc, method.access, body));
			} catch (AnalyzerException problem) {
				throw new IllegalStateException(node.name + "." + method.name + method.desc, problem);
			}
		}

		return info;
	}

	Collection<ClassInfo> classes() {
		return classes.values();
	}

	ClassInfo find(String name) {
		return classes.get(name);
	}

	/** Finds the method that a call names, in the class itself or above it. Null if a library has it. */
	MethodInfo method(String owner, String key) {
		for (ClassInfo info = find(owner); info != null; info = find(info.superName)) {
			MethodInfo method = info.methods.get(key);
			if (method != null) return method;
		}

		for (ClassInfo info : allAbove(owner)) {
			MethodInfo method = info.methods.get(key);
			if (method != null) return method;
		}

		return null;
	}

	FieldInfo field(String owner, String name) {
		for (ClassInfo info : allAbove(owner)) {
			FieldInfo field = info.fields.get(name);
			if (field != null) return field;
		}

		return null;
	}

	/** The class itself and everything that it extends or implements, as far as it is not part of a library. */
	Collection<ClassInfo> allAbove(String name) {
		Set<ClassInfo> found = new LinkedHashSet<>();
		Deque<String> open = new ArrayDeque<>(List.of(name));

		while (!open.isEmpty()) {
			ClassInfo info = find(open.poll());
			if (info != null && found.add(info)) open.addAll(info.above());
		}

		return found;
	}

	/** Every class that extends or implements this one, also over several steps. The class can be one of a library. */
	Collection<ClassInfo> allBelow(String name) {
		Set<ClassInfo> found = new HashSet<>();
		eachBelow(name, found::add);
		return found;
	}

	/** Every class that an object can have whose type is this class. */
	Collection<ClassInfo> allOf(ClassInfo info) {
		Collection<ClassInfo> all = allBelow(info.name);
		all.add(info);
		return all;
	}

	private void eachBelow(String name, Consumer<ClassInfo> action) {
		for (ClassInfo info : below.getOrDefault(name, List.of())) {
			action.accept(info);
			eachBelow(info.name, action);
		}
	}

	/** Whether the class is a list, a map or something else of a library that it adds something to. */
	boolean extendsLibrary(ClassInfo info) {
		while (find(info.superName) != null) info = find(info.superName);
		return info.superName != null && !NOTHING_TO_CALL.contains(info.superName) && !Libraries.isFrame(info.superName);
	}

	/** Whether an object of this class can be used as something of a type of a library. */
	boolean isBelow(ClassInfo info, String library) {
		return libraries(info).stream().anyMatch(above -> isBelow(above, library));
	}

	/** Whether the one type of a library is the other one, extends or implements it. */
	boolean isBelow(String library, String above) {
		return libraries.isBelow(library, above);
	}

	/**
	 * Whether a library can call a function of this type when it gets it as, or has it in, something of the other type. Maps and lists only call what
	 * tells them which entries are equal or smaller. Where they belong to different libraries the answer is yes.
	 */
	boolean mayRun(String function, String as) {
		if (function.equals(as)) return true;
		if (Libraries.isContainer(as)) return Libraries.isOrder(function);
		return !function.startsWith("java/") || !as.startsWith("java/") || libraries.isBelow(function, as);
	}

	/** Names of all methods that code can call which only knows this type of a library, and of those that only classes below it can see. */
	Set<String> methodsOf(String library) {
		return libraries.methods(library);
	}

	/** What a class extends and implements from libraries, the nearest class before the interfaces. Left out is what has no method that matters. */
	List<String> libraries(ClassInfo info) {
		List<String> found = new ArrayList<>(1);

		for (ClassInfo above : allAbove(info.name)) {
			for (String name : above.above()) {
				if (!Libraries.isLibrary(name) || NOTHING_TO_CALL.contains(name)) continue;

				if (name.equals(above.superName)) {
					found.addFirst(name);
				} else {
					found.add(name);
				}
			}
		}

		return found;
	}

	/** Every method that a call can lead to, in all classes that the object can have. Lambdas are not among them. */
	Set<MethodInfo> targets(int opcode, String owner, String key) {
		Set<MethodInfo> targets = new LinkedHashSet<>();
		MethodInfo named = method(owner, key);
		if (named != null && !named.isAbstract()) targets.add(named);

		if (opcode == Opcodes.INVOKEVIRTUAL || opcode == Opcodes.INVOKEINTERFACE) {
			if (named != null && named.isFixed()) return targets;

			for (ClassInfo info : allBelow(owner)) {
				MethodInfo method = info.isInterface() ? info.methods.get(key) : method(info.name, key);
				if (method != null && !method.isAbstract() && !method.isStatic()) targets.add(method);
			}
		}

		return targets;
	}
}
