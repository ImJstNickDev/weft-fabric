/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * What a shortcut of ours leaves out, and what other mods changed there.
 *
 * @param methods every method that may run when the original code is called
 */
record Bypassed(Set<Member> methods, List<Conflict> conflicts) {
	record Conflict(ModMixin mixin, ModMixin.Change change, Member method) {
		/** The line in weft-fabric.reviewed.txt that allows this handler for a feature, without the reason at its end. */
		String key(String feature) {
			return feature + ' ' + mixin.mod() + ' ' + mixin.name() + '#' + change.name() + ' ' + change.hash();
		}
	}

	/**
	 * Finds what the list of a feature names, and every method that one of its own handlers can cancel or wraps. A feature
	 * without a list may wrap methods to measure them, and then everything in them still runs.
	 *
	 * @param skips the list, a class of ours, or null if the feature has none
	 * @param own the mixins of the feature. A call of one of their invokers counts as a call of the method behind it
	 * @param mixins those of all other mods
	 */
	static Bypassed find(ClassNode skips, ClassFiles files, Collection<ModMixin> own, Collection<ModMixin> mixins) {
		Search search = new Search(files, mixins);

		if (skips != null) {
			addCalls(skips, files, own, search);
			if (search.methods.isEmpty()) throw new IllegalArgumentException(skips.name + " calls nothing");
		}

		for (ModMixin mixin : own) search.addReplaced(mixin, skips != null);
		search.run();
		return new Bypassed(search.methods, search.conflicts);
	}

	/** Every call in the class counts, also those in its lambdas and nested classes. None of this code is ever executed. */
	private static void addCalls(ClassNode skips, ClassFiles files, Collection<ModMixin> own, Search search) {
		Map<String, ClassNode> lists = new LinkedHashMap<>(Map.of(skips.name, skips));
		if (skips.nestMembers != null) skips.nestMembers.forEach(name -> lists.put(name, files.find(name)));

		for (ClassNode list : lists.values()) {
			for (MethodNode method : list.methods) {
				if (method.name.equals("<init>")) continue;

				for (Member call : calls(method)) {
					ClassNode ours = lists.get(call.owner());

					if (ours == null) {
						search.addReachable(behindInvoker(call, own, files));
					} else if (files.findOutline(ours.name, call.name(), call.desc()) == null) {
						// the only way to call a protected method: the compiler names our class, not the superclass that has the method
						search.addReachable(new Member(ours.superName, call.name(), call.desc()));
					}
				}
			}
		}
	}

	/** Any other call of a mixin of ours is a mistake, because it would hide that something is not checked. */
	private static Member behindInvoker(Member call, Collection<ModMixin> own, ClassFiles files) {
		for (ModMixin mixin : own) {
			if (!mixin.name().replace('.', '/').equals(call.owner())) continue;

			for (ModMixin.Change change : mixin.changes()) {
				if (change.invoked() == null || !change.name().equals(call.name()) || !change.desc().equals(call.desc())) continue;

				Member ret = new Member(mixin.targets().get(0).replace('.', '/'), change.invoked(), call.desc());
				if (files.findOutline(ret.owner(), ret.name(), ret.desc()) != null) return ret;
			}

			throw new IllegalArgumentException("there is no method of the game behind " + call);
		}

		return call;
	}

	/** Every method that is called or turned into a lambda. */
	static List<Member> calls(MethodNode method) {
		List<Member> ret = new ArrayList<>();

		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction instanceof MethodInsnNode call) {
				ret.add(new Member(call.owner, call.name, call.desc));
			} else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
				for (Object argument : dynamic.bsmArgs) {
					if (argument instanceof Handle handle && handle.getDesc().startsWith("(")) ret.add(new Member(handle.getOwner(), handle.getName(), handle.getDesc()));
				}
			}
		}

		return ret;
	}

	/**
	 * A call can end in the class that declares the method or in any subclass that overrides it. From there on the search
	 * follows private methods, lambdas and bridges, which nobody can call from outside and which are therefore missing in
	 * the list of the feature, and the methods that a mixin brings along for its own handlers.
	 */
	private static final class Search {
		final Set<Member> methods = new LinkedHashSet<>();
		final List<Conflict> conflicts = new ArrayList<>();
		private final ClassFiles files;
		private final Map<String, List<ModMixin>> byTarget = new HashMap<>();
		private final Deque<Member> open = new ArrayDeque<>();

		Search(ClassFiles files, Collection<ModMixin> mixins) {
			this.files = files;

			for (ModMixin mixin : mixins) {
				for (String target : mixin.targets()) byTarget.computeIfAbsent(target.replace('.', '/'), key -> new ArrayList<>()).add(mixin);
			}
		}

		void run() {
			while (!open.isEmpty()) {
				Member next = open.remove();
				addHidden(next);
				addChanges(next);
			}
		}

		private void add(Member method) {
			if (methods.add(method)) open.add(method);
		}

		/** Handlers of other mods in the same method do not run when one of ours has the answer. A list cannot name such a method if it is private. */
		void addReplaced(ModMixin mixin, boolean leavesOut) {
			for (String name : mixin.targets()) {
				ClassNode target = files.find(name.replace('.', '/'));
				if (target == null) continue;

				for (MethodNode method : target.methods) {
					Member member = new Member(target.name, method.name, method.desc);
					if (mixin.changes().stream().anyMatch(change -> (change.canCancel() || leavesOut && change.wraps()) && change.touches(member))) add(member);
				}
			}
		}

		/** Every class in which a call can end, as far as it has the method or a mixin could give it one. */
		private void addReachable(Member call) {
			String declaring = declaring(call.owner(), call);
			MethodNode method = declaring == null ? null : files.findOutline(declaring, call.name(), call.desc());
			boolean exact = call.name().startsWith("<") || method != null && (method.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) != 0;
			String top = declaring == null ? call.owner() : declaring;
			add(new Member(top, call.name(), call.desc()));

			for (String target : byTarget.keySet()) {
				boolean inherited = files.isSubtype(call.owner(), target) && files.isSubtype(target, top);
				if (inherited || !exact && overrides(target, call)) add(new Member(target, call.name(), call.desc()));
			}
		}

		/** An interface method can also be implemented by a class that does not know the interface, for a subclass that does. */
		private boolean overrides(String target, Member call) {
			return files.isSubtype(target, call.owner()) || files.isInterface(call.owner()) && files.findOutline(target, call.name(), call.desc()) != null;
		}

		private String declaring(String owner, Member call) {
			if (files.findOutline(owner, call.name(), call.desc()) != null) return owner;

			for (String parent : files.parents(owner)) {
				String ret = declaring(parent, call);
				if (ret != null) return ret;
			}

			return null;
		}

		private void addHidden(Member caller) {
			MethodNode method = files.findMethod(caller.owner(), caller.name(), caller.desc());
			if (method == null) return;

			boolean bridge = (method.access & Opcodes.ACC_BRIDGE) != 0;

			for (Member called : calls(method)) {
				if (!outermost(called.owner()).equals(outermost(caller.owner()))) continue;

				MethodNode target = files.findOutline(called.owner(), called.name(), called.desc());

				if (bridge) {
					addReachable(called);
				} else if (target != null && (target.access & Opcodes.ACC_PRIVATE) != 0) {
					add(called);
				}
			}
		}

		private void addChanges(Member method) {
			for (ModMixin mixin : byTarget.getOrDefault(method.owner(), List.of())) {
				for (ModMixin.Change change : mixin.changes()) {
					if (!change.touches(method)) continue;

					conflicts.add(new Conflict(mixin, change, method));

					for (String helper : change.helpers()) {
						int split = helper.indexOf('(');
						add(new Member(method.owner(), helper.substring(0, split), helper.substring(split)));
					}
				}
			}
		}

		private static String outermost(String className) {
			int end = className.indexOf('$', className.lastIndexOf('/') + 2);
			return end < 0 ? className : className.substring(0, end);
		}
	}
}
