/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.transformer.meta.MixinMerged;
import org.spongepowered.asm.util.Annotations;

/** Looks into a class after all mixins: did a mixin really arrive, and does the game call its handlers? */
final class FinalClass {
	private static final String MARK = Type.getDescriptor(MixinMerged.class);

	private final String name;
	private final ClassNode node;
	private final Map<Member, MethodNode> methods = new HashMap<>();

	FinalClass(ClassNode node) {
		this.name = node.name.replace('/', '.');
		this.node = node;
		for (MethodNode method : node.methods) methods.put(new Member(node.name, method.name, method.desc), method);
	}

	/** Everything the mixin should have done to this class but did not. */
	List<String> problems(ModMixin mixin) {
		if (!isApplied(mixin)) return List.of(mixin.name() + " was not applied to " + name);

		return mixin.changes().stream().map(change -> problem(mixin, change)).filter(Objects::nonNull).toList();
	}

	/** Returns null if the method is there and, if it is a handler, the methods it was written for call it. */
	String problem(ModMixin mixin, ModMixin.Change change) {
		if (change.name().equals("<clinit>")) return null; // becomes a part of the one that the class has

		String title = mixin.name() + '#' + change.name();
		Set<Member> merged = new HashSet<>();

		methods.forEach((member, method) -> {
			if (!member.desc().equals(change.desc())) return;

			boolean ours = isFrom(mixin, method.visibleAnnotations) && isNamed(member.name(), mixin.mod(), change.name());
			if (ours || isShared(method, change)) merged.add(member);
		});

		if (merged.isEmpty()) return title + " was not applied to " + name;

		int calls = 0;

		for (ModMixin.Selector selector : change.selectors()) {
			int found = countCalls(methods.keySet().stream().filter(selector::matches).toList(), merged);
			if (found == 0) return title + " was not injected into " + selector.text() + " of " + name;

			calls += found;
		}

		return change.isInjector() && calls < change.expect() ? title + " was injected in " + calls + " instead of " + change.expect() + " places of " + name : null;
	}

	/** Every mixin leaves its interface or a mark on what it adds. */
	private boolean isApplied(ModMixin mixin) {
		List<String> interfaces = mixin.isAccessor() ? List.of(mixin.name()) : mixin.changes().isEmpty() ? mixin.interfaces() : List.of();
		return node.interfaces.stream().anyMatch(added -> interfaces.contains(added.replace('/', '.')))
				|| node.methods.stream().anyMatch(method -> isFrom(mixin, method.visibleAnnotations))
				|| node.fields.stream().anyMatch(field -> isFrom(mixin, field.visibleAnnotations));
	}

	private static boolean isFrom(ModMixin mixin, List<AnnotationNode> annotations) {
		AnnotationNode mark = Annotations.get(annotations, MARK);
		return mark != null && mixin.name().equals(Annotations.getValue(mark, "mixin"));
	}

	/** The class name of the mixin that brought the method, or an empty text. */
	static String mixinOf(MethodNode method) {
		AnnotationNode mark = Annotations.get(method.visibleAnnotations, MARK);
		return mark == null ? "" : Annotations.getValue(mark, "mixin");
	}

	/** Many mods bring the same accessor or the same bridge of the compiler. Mixin keeps one and makes sure that it fits all. */
	private static boolean isShared(MethodNode method, ModMixin.Change change) {
		boolean bridge = (method.access & Opcodes.ACC_BRIDGE) != 0;
		boolean accessor = change.isAccessor() && (Annotations.getVisible(method, Accessor.class) != null || Annotations.getVisible(method, Invoker.class) != null);
		return method.name.equals(change.name()) && (bridge || accessor);
	}

	/**
	 * Mixin only renames handlers and what would clash with another method. The old name is then one of several parts with
	 * $ signs between them, without the mod at its start if the author put it there.
	 */
	private static boolean isNamed(String merged, String mod, String original) {
		boolean repeatsMod = original.length() > mod.length() + 1 && original.startsWith(mod) && "_$".indexOf(original.charAt(mod.length())) >= 0;
		return merged.equals(original) || ('$' + merged + '$').contains('$' + (repeatsMod ? original.substring(mod.length() + 1) : original) + '$');
	}

	/** Counts the calls in the given methods and in all their parts. */
	private int countCalls(List<Member> from, Set<Member> wanted) {
		return (int) withParts(from).stream().flatMap(method -> Bypassed.calls(method).stream()).filter(wanted::contains).count();
	}

	/** The given methods, followed by the parts that mixins and the compiler split off from them. */
	List<MethodNode> withParts(List<Member> from) {
		Deque<Member> open = new ArrayDeque<>(from);
		Set<Member> seen = new LinkedHashSet<>(from);

		while (!open.isEmpty()) {
			for (Member called : Bypassed.calls(methods.get(open.remove()))) {
				if (isPart(methods.get(called)) && seen.add(called)) open.add(called);
			}
		}

		return seen.stream().map(methods::get).toList();
	}

	private static boolean isPart(MethodNode method) {
		return method != null && ((method.access & Opcodes.ACC_SYNTHETIC) != 0 || method.name.contains("mixinextras$") || Annotations.get(method.visibleAnnotations, MARK) != null);
	}
}
