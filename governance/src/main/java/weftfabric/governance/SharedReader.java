/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.List;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.util.Annotations;
import weftfabric.governance.SharedMember.Treatment;
import weftfabric.launch.SharedState;

/** Reads a class in which a feature declares changes of the final code, see {@link SharedState}. */
final class SharedReader {
	private static final int PUBLIC_STATIC = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;

	private final String declaredIn;
	/** The class that has the members, with slashes. */
	private final String owner;
	private final ClassFiles ours;
	private final List<SharedMember> members = new ArrayList<>();

	private SharedReader(String declaredIn, String owner, ClassFiles ours) {
		this.declaredIn = declaredIn;
		this.owner = owner;
		this.ours = ours;
	}

	/**
	 * Our methods are looked up too: the JVM would only miss one when the game gets there.
	 *
	 * @param targets the classes in its {@code @Mixin}, with the names of the running game
	 * @param ours the classes of the runtime mod
	 * @throws IllegalArgumentException if the declaration is wrong, with the reason
	 */
	static List<SharedMember> read(ClassNode node, List<String> targets, ClassFiles ours) {
		if (targets.size() != 1) throw new IllegalArgumentException("its @Mixin has to name one class, not " + targets.size());

		SharedReader reader = new SharedReader(node.name.replace('/', '.'), targets.get(0).replace('.', '/'), ours);
		node.fields.forEach(reader::read);
		node.methods.stream().filter(method -> !method.name.startsWith("<")).forEach(reader::read);
		return reader.members;
	}

	private void read(FieldNode field) {
		AnnotationNode context = Annotations.getInvisible(field, SharedState.Context.class);
		AnnotationNode replace = Annotations.getInvisible(field, SharedState.Replace.class);
		AnnotationNode check = Annotations.getInvisible(field, SharedState.Check.class);
		checkMember(field.name, Annotations.getVisible(field, Shadow.class), context != null || replace != null || check != null);

		Member member = new Member(owner, field.name, field.desc);
		boolean isStatic = (field.access & Opcodes.ACC_STATIC) != 0;

		if (context != null) {
			boolean hasWrite = !Annotations.getValue(context, "write", "").isEmpty();
			Member read = method(context, "read", isStatic, "", field.desc);
			Member write = hasWrite ? method(context, "write", isStatic, field.desc, "V") : null;
			members.add(new SharedMember(Treatment.CONTEXT, declaredIn, member, isStatic, number(context, "reads"), read, number(context, "writes"), write));
		}

		if (replace != null) members.add(new SharedMember(Treatment.REPLACE, declaredIn, member, isStatic, number(replace, "count"), method(replace, "method", true, field.desc, field.desc), 0, null));
		if (check != null) members.add(new SharedMember(Treatment.CHECK, declaredIn, member, isStatic, number(check, "count"), method(check, "method", isStatic, "", "V"), 0, null));
	}

	private void read(MethodNode method) {
		AnnotationNode lock = Annotations.getInvisible(method, SharedState.Lock.class);
		AnnotationNode thread = Annotations.getInvisible(method, SharedState.Thread.class);
		checkMember(method.name, Annotations.getVisible(method, Shadow.class), lock != null || thread != null);

		Member member = new Member(owner, method.name, method.desc);
		boolean isStatic = (method.access & Opcodes.ACC_STATIC) != 0;
		if (lock != null) members.add(new SharedMember(Treatment.LOCK, declaredIn, member, isStatic, number(lock, "handlers"), null, 0, null));
		if (thread != null) members.add(new SharedMember(Treatment.THREAD, declaredIn, member, isStatic, number(thread, "count"), method(thread, "method", isStatic, "", "Ljava/lang/Thread;"), 0, null));
	}

	/** Without {@code @Shadow} the build would leave the name as it is in the source, and nothing else in this class is ever used. */
	private static void checkMember(String name, AnnotationNode shadow, boolean isDeclared) {
		if (shadow == null || !isDeclared) throw new IllegalArgumentException(name + " needs @Shadow and an annotation of SharedState");
	}

	private static int number(AnnotationNode annotation, String key) {
		return Annotations.getValue(annotation, key, 0);
	}

	/** The method takes the object, if there is one, and then {@code value}. Some classes of the game are hidden, so {@code Object} is good enough. */
	private Member method(AnnotationNode annotation, String key, boolean isStatic, String value, String result) {
		String by = Annotations.<Type>getValue(annotation, "by").getInternalName();
		String name = Annotations.getValue(annotation, key);
		ClassNode type = ours.find(by);
		boolean isPublic = type != null && (type.access & (Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE)) == Opcodes.ACC_PUBLIC;

		for (String object : isStatic ? List.of("") : List.of('L' + owner + ';', "Ljava/lang/Object;")) {
			MethodNode method = ours.findMethod(by, name, '(' + object + value + ')' + result);
			if (isPublic && method != null && (method.access & PUBLIC_STATIC) == PUBLIC_STATIC) return new Member(by, name, method.desc);
		}

		String wanted = '(' + (isStatic ? "" : 'L' + owner + ';') + value + ')' + result;
		throw new IllegalArgumentException("there is no public static method " + new Member(by, name, wanted) + " in a public class");
	}
}
