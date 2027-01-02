/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.testkit.agent;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/** Knows which class has the field that an instruction means. Code may name a subclass instead. */
final class ClassIndex {
	/** The name, the superclass and the fields of a class with their access flags. An interface only has constants, so it counts as empty. */
	private record Type(String name, String parent, Map<String, Integer> fields) {
		private static Type of(ClassNode node) {
			if ((node.access & Opcodes.ACC_INTERFACE) != 0) return new Type(node.name, null, Map.of());

			return new Type(node.name, node.superName, node.fields.stream().collect(Collectors.toMap(Type::key, field -> field.access, (first, second) -> first)));
		}

		private static String key(FieldNode field) {
			return field.name + ":" + field.desc;
		}
	}

	/** A field with the class that has it. */
	record Field(String owner, String name, String descriptor, int access) {
	}

	/** Empty for classes that nobody can read, for example because they are made while the game runs. */
	private final Map<String, Optional<Type>> types = new ConcurrentHashMap<>();

	/** This is how the class really is, after all mixins. In the jar it may have fewer fields. */
	void add(ClassNode node) {
		types.put(node.name, Optional.of(Type.of(node)));
	}

	/** Null for fields without a mark because nobody watches their class, and for those of interfaces and of unknown classes. */
	Field find(ClassLoader loader, String owner, String name, String descriptor) {
		for (Optional<Type> type = get(loader, owner); type.isPresent(); type = get(loader, type.get().parent)) {
			Integer access = type.get().fields.get(name + ":" + descriptor);
			if (access != null) return new Field(type.get().name, name, descriptor, access);
		}

		return null;
	}

	private Optional<Type> get(ClassLoader loader, String name) {
		if (loader == null || name == null || !TouchedClasses.hasMarks(name)) return Optional.empty();

		Optional<Type> known = types.get(name);
		if (known != null) return known;

		Optional<Type> found = read(loader, name);
		Optional<Type> other = types.putIfAbsent(name, found);
		return other == null ? found : other;
	}

	private static Optional<Type> read(ClassLoader loader, String name) {
		try (InputStream file = loader.getResourceAsStream(name + ".class")) {
			if (file == null) return Optional.empty();

			ClassNode node = new ClassNode();
			new ClassReader(file).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
			return Optional.of(Type.of(node));
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
