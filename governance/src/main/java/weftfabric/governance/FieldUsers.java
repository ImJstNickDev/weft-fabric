/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.util.Annotations;
import weftfabric.governance.SharedMember.Treatment;

import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.transformer.EnvironmentStrippingData;
import net.fabricmc.loader.impl.util.log.Log;

/**
 * Finds the classes that use the fields that features want changed. A field that is public, or that a mod makes accessible,
 * can be used anywhere in the game and in all mods, so every class file is looked at, but only at its constant pool: it has one
 * entry for each field that the code uses. This takes one to two seconds for 77,000 classes on 8 cores, and it is only done if
 * a feature that is on changes a field.
 */
final class FieldUsers {
	private static final int FIELD_TAG = 9;

	/** A class file that uses a field. {@code owner} is the class that it names for it, which can also be a subclass. */
	private record Use(SharedMember wanted, String owner, String className, boolean isMixin) { }

	private final Inventory inventory;
	private final ClassFiles files;
	/** By name and descriptor of the field. In mods several classes can have fields that look the same. */
	private final Map<String, List<SharedMember>> wanted;

	FieldUsers(Collection<SharedMember> wanted, Inventory inventory) {
		this.inventory = inventory;
		this.files = new ClassFiles(inventory::readClass);
		this.wanted = wanted.stream().filter(SharedMember::isField).collect(Collectors.groupingBy(next -> next.member().name() + ' ' + next.member().desc()));
	}

	/** Returns the classes that have to be changed for each field, with dots. */
	Map<SharedMember, Set<String>> find() {
		if (wanted.isEmpty()) return Map.of();

		return classes(inventory.mods().parallelStream().filter(mod -> !mod.id().equals("java")).flatMap(mod -> mod.roots().stream()).flatMap(this::usesBelow));
	}

	/** The same for mixins that were added after the search. */
	Map<SharedMember, Set<String>> findLate() {
		if (wanted.isEmpty()) return Map.of();

		return classes(inventory.late.values().stream().flatMap(bytes -> uses(bytes).stream()));
	}

	private Map<SharedMember, Set<String>> classes(Stream<Use> uses) {
		Map<SharedMember, Set<String>> ret = new HashMap<>();

		for (Use use : uses.toList()) {
			ModMixin mixin = inventory.mixins.get(use.className);
			Set<String> classes = ret.computeIfAbsent(use.wanted, key -> new HashSet<>());

			if (mixin != null) {
				classes.addAll(mixin.targets()); // this is where its code ends up
			} else if (!use.isMixin && hasField(use.owner, use.wanted.member().owner())) {
				classes.add(use.className);
			}
		}

		return ret;
	}

	/** True if {@code owner} means the class {@code declaring} or a subclass. A class inside of a mixin names the mixin for the fields of its targets. */
	private boolean hasField(String owner, String declaring) {
		ModMixin mixin = inventory.mixins.get(owner.replace('/', '.'));
		if (mixin == null) return files.isSubtype(owner, declaring);

		return mixin.targets().stream().anyMatch(target -> files.isSubtype(target.replace('.', '/'), declaring));
	}

	private Stream<Use> usesBelow(Path root) {
		try (Stream<Path> paths = Files.walk(root)) {
			List<Use> ret = new ArrayList<>();

			for (Path path : (Iterable<Path>) paths::iterator) {
				if (!path.toString().endsWith(".class")) continue;

				try {
					ret.addAll(uses(Files.readAllBytes(path)));
				} catch (RuntimeException e) {
					// it is broken or made for a newer Java, and the loader reads classes in the same way before the game gets them
					Log.debug(Governance.LOG, "weft-fabric cannot read " + path + ", so nobody can load it", e);
				}
			}

			return ret.stream();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private List<Use> uses(byte[] bytes) {
		ClassReader file = new ClassReader(bytes);
		char[] buffer = new char[file.getMaxStringLength()];
		List<Use> ret = new ArrayList<>();

		for (int i = 1; i < file.getItemCount(); i++) {
			int item = file.getItem(i); // behind its tag, 0 if it is the second half of a long or double
			if (item == 0 || file.readByte(item - 1) != FIELD_TAG) continue;

			int nameAndType = file.getItem(file.readUnsignedShort(item + 2));
			Member field = new Member(file.readClass(item, buffer), file.readUTF8(nameAndType, buffer), file.readUTF8(nameAndType + 2, buffer));
			List<SharedMember> found = wanted.get(field.name() + ' ' + field.desc());
			if (found == null) continue;

			EnvironmentStrippingData client = new EnvironmentStrippingData(Opcodes.ASM9, EnvType.SERVER.toString());
			file.accept(client, ClassReader.SKIP_CODE);
			if (client.stripEntireClass()) return List.of(); // a server cannot load it

			ClassNode type = ModMixin.parse(file);
			boolean isMixin = Annotations.getInvisible(type, Mixin.class) != null, onlyReads = onlyReads(type, field);

			for (SharedMember next : found) {
				if (!onlyReads || next.treatment() == Treatment.CONTEXT) ret.add(new Use(next, field.owner(), type.name.replace('/', '.'), isMixin));
			}
		}

		return ret;
	}

	/** Public fields are read in many classes, but CONTEXT is the only treatment that changes a read. */
	private static boolean onlyReads(ClassNode type, Member field) {
		for (MethodNode method : type.methods) {
			for (AbstractInsnNode instruction : method.instructions) {
				if (instruction instanceof FieldInsnNode access) {
					boolean isWrite = access.getOpcode() == Opcodes.PUTFIELD || access.getOpcode() == Opcodes.PUTSTATIC;
					if (isWrite && new Member(access.owner, access.name, access.desc).equals(field)) return false;
				} else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
					for (Object argument : dynamic.bsmArgs) {
						if (argument instanceof Handle handle && new Member(handle.getOwner(), handle.getName(), handle.getDesc()).equals(field)) return false;
					}
				}
			}
		}

		return true;
	}
}
