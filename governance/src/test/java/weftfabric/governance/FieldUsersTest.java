/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.spongepowered.asm.mixin.Mixin;
import weftfabric.governance.SharedMember.Treatment;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public class FieldUsersTest {
	private static final SharedMember READS = wanted(Treatment.CONTEXT, "Level"), WRITES = wanted(Treatment.REPLACE, "Level"), SAME_NAME = wanted(Treatment.CONTEXT, "Other");

	@TempDir
	Path folder;

	/** What a feature wants for the static field {@code ticks} of a class. Only the kind of change and the field matter here. */
	private static SharedMember wanted(Treatment treatment, String owner) {
		return new SharedMember(treatment, "Shared", new Member(owner, "ticks", "I"), true, 0, null, 0, null);
	}

	/** A class that reads a field. */
	private static TestClass reader(String name, String field) {
		return new TestClass(name, "java/lang/Object").method(Opcodes.ACC_PUBLIC, "tick", "get " + field);
	}

	private void write(String file, TestClass type) throws IOException {
		Path path = folder.resolve(file + ".class");
		Files.createDirectories(path.getParent());
		Files.write(path, type.bytes());
	}

	private Inventory inventory(String... mods) {
		return new Inventory(List.of(mods).stream().map(mod -> new ModFiles(mod, "1.0", List.of(folder.resolve(mod)), List.of())).toList());
	}

	@Test
	public void findsTheClassesThatEndUpWithTheAccess() throws IOException {
		write("minecraft/Level", new TestClass("Level", "java/lang/Object"));
		write("minecraft/Nether", new TestClass("Nether", "Level"));
		write("minecraft/Other", new TestClass("Other", "java/lang/Object"));
		write("minecraft/Unrelated", new TestClass("Unrelated", "java/lang/Object").method(Opcodes.ACC_PUBLIC, "tick", "Level.ticks"));
		write("mod/some/Reader", reader("some/Reader", "Level.ticks"));
		write("mod/some/NetherReader", reader("some/NetherReader", "Nether.ticks"));
		write("mod/some/OtherReader", reader("some/OtherReader", "Other.ticks"));
		write("mod/some/Writer", new TestClass("some/Writer", "java/lang/Object").method(Opcodes.ACC_PUBLIC, "tick", "put Level.ticks"));
		write("mod/META-INF/versions/21/some/NewReader", reader("some/NewReader", "Level.ticks"));
		write("mod/some/LevelMixin", reader("some/LevelMixin", "some/LevelMixin.ticks"));
		write("java/Reader", reader("Reader", "Level.ticks"));
		Files.writeString(folder.resolve("mod/Broken.class"), "not a class");

		// no compiler does this, but the class can write the field
		TestClass handle = new TestClass("some/Handle", "java/lang/Object");
		handle.node.visitMethod(Opcodes.ACC_PUBLIC, "tick", "()V", null, null)
				.visitInvokeDynamicInsn("run", "()V", new Handle(Opcodes.H_INVOKESTATIC, "Bootstrap", "make", "()V", false), new Handle(Opcodes.H_PUTSTATIC, "Level", "ticks", "I", false));
		write("mod/some/Handle", handle);

		// a server uses neither of them
		TestClass client = reader("some/Screen", "Level.ticks"), unused = reader("some/UnusedMixin", "Level.ticks");
		client.node.visitAnnotation(Type.getDescriptor(Environment.class), false).visitEnum("value", Type.getDescriptor(EnvType.class), "CLIENT");
		unused.node.visitAnnotation(Type.getDescriptor(Mixin.class), false);
		write("mod/some/Screen", client);
		write("mod/some/UnusedMixin", unused);

		Inventory inventory = inventory("minecraft", "mod", "java");
		inventory.mixins.put("some.LevelMixin", TestClass.mixin("some.LevelMixin", "game.Target", "onTick", "tick"));
		Map<SharedMember, Set<String>> found = new FieldUsers(List.of(READS, WRITES, SAME_NAME), inventory).find();
		assertEquals(Set.of("some.Reader", "some.NetherReader", "some.NewReader", "some.Writer", "some.Handle", "game.Target"), found.get(READS));
		assertEquals(Set.of("some.Writer", "some.Handle"), found.get(WRITES), "nothing changes in a class that only reads it");
		assertEquals(Set.of("some.OtherReader", "game.Target"), found.get(SAME_NAME), "only the final code shows whose field a mixin means");
	}

	/** It names the mixin as the owner of the field. Mixin makes another class from it for every target. */
	@Test
	public void findsClassesInsideOfMixins() throws IOException {
		write("minecraft/Level", new TestClass("Level", "java/lang/Object"));
		write("minecraft/Nether", new TestClass("Nether", "Level"));
		write("minecraft/Other", new TestClass("Other", "java/lang/Object"));
		write("mod/some/NetherMixin$1", reader("some/NetherMixin$1", "some/NetherMixin.ticks"));
		write("mod/some/OtherMixin$1", reader("some/OtherMixin$1", "some/OtherMixin.ticks"));
		write("mod/some/LateMixin$1", reader("some/LateMixin$1", "some/LateMixin.ticks"));

		Inventory inventory = inventory("minecraft", "mod");
		inventory.mixins.put("some.NetherMixin", TestClass.mixin("some.NetherMixin", "Nether"));
		inventory.mixins.put("some.OtherMixin", TestClass.mixin("some.OtherMixin", "Other"));
		FieldUsers users = new FieldUsers(List.of(READS), inventory);
		assertEquals(Map.of(READS, Set.of("some.NetherMixin$1")), users.find());

		// a plugin adds this one while the server starts
		TestClass late = new TestClass("some/LateMixin", "java/lang/Object");
		late.node.visitInnerClass("some/LateMixin$1", null, null, 0);
		late.node.visitInnerClass("Level$Holder", "Level", "Holder", 0);
		late.node.visitAnnotation(Type.getDescriptor(Mixin.class), false).visitArray("targets").visit(null, "Level");
		inventory.addLate(late.node);
		assertEquals(Map.of(READS, Set.of("some.LateMixin$1")), users.findLate());
	}

	@Test
	public void readsNothingWithoutAField() {
		assertEquals(Map.of(), new FieldUsers(List.of(), inventory("missing")).find());
	}
}
