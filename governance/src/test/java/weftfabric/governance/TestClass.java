/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

/** A small class for a test. Its methods take nothing, return nothing and only call others. */
final class TestClass {
	final ClassNode node = new ClassNode();

	TestClass(String name, String parent, String... interfaces) {
		node.visit(Opcodes.V21, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, name, null, parent, interfaces);
	}

	TestClass asInterface() {
		node.access = Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT;
		return this;
	}

	/** The calls are written as {@code Owner.name}, or as {@code lambda Owner.name} for a method that becomes a lambda. {@code get Owner.name} reads a static int and {@code put Owner.name} writes it. */
	TestClass method(int access, String name, String... calls) {
		MethodNode method = (MethodNode) node.visitMethod(access, name, "()V", null, null);

		for (String call : calls) {
			String[] parts = call.replaceFirst("^(lambda|get|put) ", "").split("\\.");

			if (call.startsWith("lambda ")) {
				method.visitInvokeDynamicInsn("run", "()Ljava/lang/Runnable;", new Handle(Opcodes.H_INVOKESTATIC, "Bootstrap", "make", "()V", false), new Handle(Opcodes.H_INVOKESTATIC, parts[0], parts[1], "()V", false));
				method.visitInsn(Opcodes.POP);
			} else if (call.startsWith("get ")) {
				method.visitFieldInsn(Opcodes.GETSTATIC, parts[0], parts[1], "I");
				method.visitInsn(Opcodes.POP);
			} else if (call.startsWith("put ")) {
				method.visitInsn(Opcodes.ICONST_0);
				method.visitFieldInsn(Opcodes.PUTSTATIC, parts[0], parts[1], "I");
			} else {
				method.visitMethodInsn(Opcodes.INVOKESTATIC, parts[0], parts[1], "()V", false);
			}
		}

		method.visitInsn(Opcodes.RETURN);
		return this;
	}

	/** Adds a method as Mixin does it. */
	TestClass merged(String mixin, String name, String... calls) {
		method(Opcodes.ACC_PRIVATE, name, calls);
		Annotations.setVisible(node.methods.get(node.methods.size() - 1), MixinMerged.class, "mixin", mixin);
		return this;
	}

	byte[] bytes() {
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}

	static ClassFiles.Source source(TestClass... classes) {
		Map<String, byte[]> ret = new HashMap<>();
		for (TestClass next : classes) ret.put(next.node.name, next.bytes());
		return name -> ret.get(name.replace('.', '/'));
	}

	/** A mixin of the mod {@code mod} with one injector called {@code handler}, in the given methods. */
	static ModMixin mixin(String name, String target, String handler, String... methods) {
		List<ModMixin.Selector> selectors = List.of(methods).stream().map(method -> ModMixin.Selector.of(method, Map.of())).toList();
		return mixin(name, target, new ModMixin.Change(handler, "()V", "@Inject", selectors, 1, List.of(), "0123456789abcdef"));
	}

	static ModMixin mixin(String name, String target, ModMixin.Change... changes) {
		return new ModMixin("mod", "mod.mixins.json", name, "class", List.of(target), 1000, List.of(), List.of(), List.of(changes));
	}
}
