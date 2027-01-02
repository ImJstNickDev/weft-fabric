/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;
import weftfabric.governance.SharedChanges.Found;
import weftfabric.governance.SharedMember.Treatment;
import weftfabric.launch.SharedState;

/**
 * Changes the final code of one class as the features declare it with {@link SharedState}. This comes after all mixins, so
 * it also reaches what handlers of other mods do, and nothing that another mod does can undo it.
 *
 * <p>All places are looked up first and changed afterwards, so no declaration can hide a place from another one.
 */
final class SharedStatePass {
	/** Our mods and the tools of the test servers. */
	private static final List<String> OURS = List.of("weftfabric.runtime.", "weftfabric.testkit.");
	/** What becomes of {@code Thread::currentThread}. */
	private static final Handle CURRENT_THREAD = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/Thread", "currentThread", "()Ljava/lang/Thread;", false);

	/** Code for one instruction. */
	private record Edit(SharedMember wanted, MethodNode method, AbstractInsnNode place, InsnList code) { }

	private final ClassNode node;
	private final ClassFiles files;
	/** Code that goes in front of the instruction. */
	private final List<Edit> before = new ArrayList<>();
	/** Code that takes its place. */
	private final Map<AbstractInsnNode, Edit> instead = new LinkedHashMap<>();
	private boolean locked;

	private SharedStatePass(ClassNode node, ClassFiles files) {
		this.node = node;
		this.files = files;
	}

	/**
	 * Returns the same array if nothing changes. What is found goes into {@link FeatureSwitch#shared}.
	 *
	 * @param features those that are on and change this class
	 * @param files all classes as they are in the jars
	 */
	static byte[] apply(byte[] bytes, Collection<FeatureSwitch> features, ClassFiles files) {
		if (features.stream().allMatch(feature -> feature.shared.isEmpty())) return bytes;

		return FinalPass.run(bytes, node -> new SharedStatePass(node, files).change(features));
	}

	private boolean change(Collection<FeatureSwitch> features) {
		for (FeatureSwitch feature : features) {
			for (SharedMember member : feature.shared.members()) feature.shared.put(member, node.name.replace('/', '.'), find(member, feature.mixinNames()));
		}

		for (Edit edit : before) edit.method.instructions.insertBefore(edit.place, edit.code);

		for (Edit edit : instead.values()) {
			edit.method.instructions.insertBefore(edit.place, edit.code);
			edit.method.instructions.remove(edit.place);
		}

		return locked || !before.isEmpty() || !instead.isEmpty();
	}

	/** {@code ownMixins} are the mixins of the feature. */
	private Found find(SharedMember wanted, Set<String> ownMixins) {
		Found ret = new Found();
		boolean isFinal = false;

		if (node.name.equals(wanted.member().owner())) {
			int access = access(wanted.member());

			if (access < 0) {
				ret.problems().add("there is no such " + (wanted.isField() ? "field" : "method"));
				return ret;
			}

			if (isStatic(access) != wanted.isStatic()) {
				ret.problems().add("it is " + (isStatic(access) ? "static" : "not static"));
				return ret;
			}

			isFinal = wanted.isField() && (access & Opcodes.ACC_FINAL) != 0;
			if (wanted.treatment() == Treatment.LOCK) lock(wanted, ret);
			if (wanted.treatment() == Treatment.THREAD) parts(wanted).stream().filter(part -> !isOwn(part, wanted, ownMixins)).forEach(part -> findQuestions(part, wanted, ret));
		}

		if (wanted.isField()) {
			for (MethodNode method : node.methods) {
				if (!isOwn(method, wanted, ownMixins)) findAccesses(method, wanted, isFinal, ret);
			}
		}

		return ret;
	}

	/** Returns -1 if the class does not have the member. */
	private int access(Member member) {
		for (FieldNode field : node.fields) {
			if (field.name.equals(member.name()) && field.desc.equals(member.desc())) return field.access;
		}

		for (MethodNode method : node.methods) {
			if (method.name.equals(member.name()) && method.desc.equals(member.desc())) return method.access;
		}

		return -1;
	}

	private static boolean isStatic(int access) {
		return (access & Opcodes.ACC_STATIC) != 0;
	}

	/** The method itself, which comes first, and what mixins and the compiler split off from it. */
	private List<MethodNode> parts(SharedMember wanted) {
		return new FinalClass(node).withParts(List.of(wanted.member()));
	}

	/** Here the real field stays. Code that a mixin puts into a constructor cannot be told from the rest of it. */
	private boolean isOwn(MethodNode method, SharedMember wanted, Set<String> ownMixins) {
		return node.name.equals(wanted.call().owner()) || !method.name.startsWith("<") && ownMixins.contains(FinalClass.mixinOf(method));
	}

	/** Notes a place for the count. Code of ours is changed like all other code but not counted: it can go off with another feature, or be there only in tests. */
	private void note(MethodNode method, List<String> places) {
		String mixin = FinalClass.mixinOf(method);
		String className = node.name.replace('/', '.');
		if (OURS.stream().anyMatch(ours -> className.startsWith(ours) || mixin.startsWith(ours))) return;

		places.add(className + '.' + method.name + (mixin.isEmpty() ? "" : " of " + mixin));
	}

	private void lock(SharedMember wanted, Found found) {
		List<MethodNode> parts = parts(wanted);
		MethodNode method = parts.get(0);

		if ((method.access & Opcodes.ACC_ABSTRACT) != 0 || (node.access & Opcodes.ACC_INTERFACE) != 0) {
			found.problems().add("the JVM has no locks for a method without code or of an interface");
			return;
		}

		method.access |= Opcodes.ACC_SYNCHRONIZED;
		locked = true;
		parts.stream().filter(part -> !FinalClass.mixinOf(part).isEmpty()).forEach(part -> note(part, found.places()));
	}

	private void findQuestions(MethodNode method, SharedMember wanted, Found found) {
		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction instanceof InvokeDynamicInsnNode dynamic && List.of(dynamic.bsmArgs).contains(CURRENT_THREAD)) found.problems().add(method.name + " asks for the thread through a handle, which cannot be changed");
			if (!(instruction instanceof MethodInsnNode call) || !call.owner.equals("java/lang/Thread") || !call.name.equals("currentThread")) continue;

			note(method, found.places());

			if (isStatic(method.access) != wanted.isStatic()) {
				found.problems().add(method.name + " asks for the thread, but does not know the object");
				continue;
			}

			InsnList question = new InsnList();
			if (!wanted.isStatic()) question.add(new VarInsnNode(Opcodes.ALOAD, 0));
			question.add(call(wanted.call()));
			replace(new Edit(wanted, method, instruction, question), found);
		}
	}

	private void findAccesses(MethodNode method, SharedMember wanted, boolean isFinal, Found found) {
		for (AbstractInsnNode instruction : method.instructions) {
			if (instruction instanceof FieldInsnNode access && isField(access.owner, access.name, access.desc, wanted.member())) {
				boolean isWrite = access.getOpcode() == Opcodes.PUTFIELD || access.getOpcode() == Opcodes.PUTSTATIC;

				if (wanted.treatment() == Treatment.CONTEXT) {
					if (!isWrite || !isFinal) moveToContext(method, access, isWrite, wanted, found);
				} else if (isWrite) {
					note(method, found.places());
					before.add(new Edit(wanted, method, access, wanted.treatment() == Treatment.REPLACE ? codeOf(wanted.call()) : check(wanted)));
				}
			} else if (instruction instanceof InvokeDynamicInsnNode dynamic) {
				for (Object argument : dynamic.bsmArgs) {
					if (!(argument instanceof Handle handle) || !isField(handle.getOwner(), handle.getName(), handle.getDesc(), wanted.member())) continue;

					// records read their fields like this in equals, hashCode and toString
					boolean isWrite = handle.getTag() == Opcodes.H_PUTFIELD || handle.getTag() == Opcodes.H_PUTSTATIC;
					if (isWrite || wanted.treatment() == Treatment.CONTEXT) found.problems().add(method.name + " uses it through a handle, which cannot be changed");
				}
			}
		}
	}

	private void moveToContext(MethodNode method, FieldInsnNode access, boolean isWrite, SharedMember wanted, Found found) {
		note(method, isWrite ? found.writes() : found.places());
		Member call = isWrite ? wanted.write() : wanted.call();

		if (call == null) {
			found.problems().add(method.name + " writes it, but the declaration has no method for that");
		} else {
			replace(new Edit(wanted, method, access, codeOf(call)), found);
		}
	}

	private void replace(Edit edit, Found found) {
		Edit other = instead.putIfAbsent(edit.place, edit);
		String problem = other == null ? null : "the same code is already changed by " + other.wanted;
		if (problem != null && !found.problems().contains(problem)) found.problems().add(problem);
	}

	private static MethodInsnNode call(Member method) {
		return new MethodInsnNode(Opcodes.INVOKESTATIC, method.owner(), method.name(), method.desc(), false);
	}

	private static InsnList codeOf(Member method) {
		InsnList ret = new InsnList();
		ret.add(call(method));
		return ret;
	}

	/** On the stack are the object, if there is one, and the new value. Both have to be there afterwards. */
	private static InsnList check(SharedMember wanted) {
		InsnList ret = codeOf(wanted.call());
		if (wanted.isStatic()) return ret;

		boolean isWide = Type.getType(wanted.member().desc()).getSize() == 2; // long and double take two places
		InsnList object = new InsnList();
		object.add(new InsnNode(isWide ? Opcodes.DUP2_X1 : Opcodes.DUP2));
		object.add(new InsnNode(isWide ? Opcodes.POP2 : Opcodes.POP));
		if (isWide) object.add(new InsnNode(Opcodes.DUP_X2));
		ret.insert(object);
		return ret;
	}

	/** Code may name a subclass of the class that has the field. */
	private boolean isField(String owner, String name, String desc, Member wanted) {
		return name.equals(wanted.name()) && desc.equals(wanted.desc()) && wanted.owner().equals(declaring(owner, wanted));
	}

	/** Returns the class that has the field the JVM would find, or null. A subclass can have another field with the same name. */
	private String declaring(String className, Member field) {
		if (className.equals(field.owner())) return className;

		ClassNode type = className.equals(node.name) ? node : files.find(className);
		if (type == null) return null;
		if (type.fields.stream().anyMatch(own -> own.name.equals(field.name()) && own.desc.equals(field.desc()))) return className;

		List<String> parents = files.parents(className);
		Collections.reverse(parents); // for fields the JVM asks the superclass last

		for (String parent : parents) {
			String ret = declaring(parent, field);
			if (ret != null) return ret;
		}

		return null;
	}
}
