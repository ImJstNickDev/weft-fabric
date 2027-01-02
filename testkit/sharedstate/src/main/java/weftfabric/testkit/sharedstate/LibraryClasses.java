/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.sharedstate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** What classes of libraries extend and which methods they have. Those of the JDK come from the JDK that runs this program. */
final class LibraryClasses {
	private record Library(List<String> above, Set<String> methods) {
	}

	/** Where a class file says for which Java it is. */
	private static final int VERSION = 7;
	private static final Library UNKNOWN = new Library(List.of(), Set.of());

	private final Map<String, byte[]> recorded;
	private final Map<String, Library> read = new ConcurrentHashMap<>();
	private final Map<String, Set<String>> methods = new ConcurrentHashMap<>();

	LibraryClasses(Map<String, byte[]> recorded) {
		this.recorded = recorded;
	}

	/** Whether the one type is the other one, extends or implements it. */
	boolean isBelow(String type, String above) {
		return allAbove(type).contains(above);
	}

	/**
	 * Names of all methods that code can call which only knows this type, and of those that only classes below it can see. Those of every object are left
	 * out. Null if nobody knows the type.
	 */
	Set<String> methods(String type) {
		if (find(type) == UNKNOWN) return null;

		return methods.computeIfAbsent(type, key -> {
			Set<String> names = new HashSet<>();
			for (String above : allAbove(type)) names.addAll(above.equals("java/lang/Object") ? Set.of() : find(above).methods);
			return names;
		});
	}

	private Set<String> allAbove(String type) {
		Set<String> found = new LinkedHashSet<>();
		Deque<String> open = new ArrayDeque<>(List.of(type));

		while (!open.isEmpty()) {
			String name = open.poll();
			if (found.add(name)) open.addAll(find(name).above);
		}

		return found;
	}

	private Library find(String name) {
		return read.computeIfAbsent(name, key -> {
			byte[] code = recorded.containsKey(name) ? recorded.get(name) : ofJdk(name);
			return code == null ? UNKNOWN : read(new ClassReader(code));
		});
	}

	private static byte[] ofJdk(String name) {
		try (InputStream file = ClassLoader.getSystemResourceAsStream(name + ".class")) {
			if (file == null) return null;

			byte[] code = file.readAllBytes();
			code[VERSION] = Opcodes.V21; // only names are read, and those are the same in files for a newer Java
			return code;
		} catch (IOException problem) {
			throw new UncheckedIOException(problem);
		}
	}

	private static Library read(ClassReader code) {
		List<String> above = new ArrayList<>(List.of(code.getInterfaces()));
		if (code.getSuperName() != null) above.addFirst(code.getSuperName());
		Set<String> methods = new HashSet<>();

		code.accept(new ClassVisitor(Opcodes.ASM9) {
			@Override
			public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
				if ((access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC)) == 0) methods.add(name);
				return null;
			}
		}, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		return new Library(above, methods);
	}
}
