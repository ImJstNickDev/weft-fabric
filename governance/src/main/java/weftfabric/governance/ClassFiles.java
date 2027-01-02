/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/** Classes as they are in the files, without loading them. Names are written with slashes. */
final class ClassFiles {
	interface Source {
		/** Returns null if there is no such class. */
		byte[] read(String name) throws IOException;
	}

	/** The newest class files that ASM reads. */
	private static final byte NEWEST = Opcodes.V26;

	private final Source source;
	private final Map<String, ClassReader> readers = new HashMap<>();
	private final Map<String, ClassNode> nodes = new HashMap<>();
	private final Map<String, ClassNode> outlines = new HashMap<>();
	private final Map<String, Set<String>> supertypes = new HashMap<>();

	ClassFiles(Source source) {
		this.source = source;
	}

	private ClassReader reader(String name) {
		if (!readers.containsKey(name)) {
			try {
				byte[] bytes = source.read(name);
				readers.put(name, bytes == null ? null : open(bytes));
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}

		return readers.get(name);
	}

	/** The classes of a Java that is newer than ASM are read as if they were of the newest one it knows. */
	private static ClassReader open(byte[] bytes) {
		byte[] readable = bytes;

		if (((bytes[6] & 0xff) << 8 | bytes[7] & 0xff) > NEWEST) {
			readable = bytes.clone();
			readable[6] = 0;
			readable[7] = NEWEST;
		}

		return new ClassReader(readable);
	}

	/** Returns null if there is no such class. */
	ClassNode find(String name) {
		ClassReader reader = reader(name);
		return reader == null ? null : nodes.computeIfAbsent(name, key -> ModMixin.parse(reader));
	}

	/** Returns null if there is no such method in this class. */
	MethodNode findMethod(String owner, String name, String desc) {
		return find(find(owner), name, desc);
	}

	/** The same without the code of the method, which is much faster to read. */
	MethodNode findOutline(String owner, String name, String desc) {
		ClassReader reader = reader(owner);

		return find(reader == null ? null : outlines.computeIfAbsent(owner, key -> {
			ClassNode ret = new ClassNode();
			reader.accept(ret, ClassReader.SKIP_CODE);
			return ret;
		}), name, desc);
	}

	private static MethodNode find(ClassNode node, String name, String desc) {
		return node == null ? null : node.methods.stream().filter(method -> method.name.equals(name) && method.desc.equals(desc)).findFirst().orElse(null);
	}

	boolean isInterface(String name) {
		ClassReader reader = reader(name);
		return reader != null && (reader.getAccess() & Opcodes.ACC_INTERFACE) != 0;
	}

	/** The direct superclass and all direct interfaces, in the order in which the JVM looks for a method. */
	List<String> parents(String name) {
		ClassReader reader = reader(name);
		if (reader == null) return List.of();

		List<String> ret = new ArrayList<>();
		if (reader.getSuperName() != null) ret.add(reader.getSuperName());
		ret.addAll(List.of(reader.getInterfaces()));
		return ret;
	}

	boolean isSubtype(String name, String parent) {
		return supertypes(name).contains(parent);
	}

	/** The class itself and everything it extends or implements. */
	private Set<String> supertypes(String name) {
		Set<String> ret = supertypes.get(name);

		if (ret == null) {
			ret = new HashSet<>(Set.of(name));
			for (String parent : parents(name)) ret.addAll(supertypes(parent));
			supertypes.put(name, ret);
		}

		return ret;
	}
}
