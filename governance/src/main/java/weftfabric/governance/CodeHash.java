/*
 * weft-fabric - Copyright (C) 2026 ImJstNickDev and contributors
 * SPDX-License-Identifier: GPL-3.0-only
 */

package weftfabric.governance;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Hashes what a method does, so that a recompiled mod with the same code keeps its hash.
 *
 * <p>Methods of the same class that it uses count too, under numbers instead of their names: the compiler renumbers
 * lambdas whenever one is added somewhere else. Debug information, frames and the constant pool do not count.
 */
final class CodeHash extends MethodVisitor {
	/** Enough to tell two versions of a handler apart, short enough for one line. */
	static final int LENGTH = 16;

	private final StringBuilder text;
	private final ClassNode owner;
	private final Map<String, MethodNode> ownMethods = new HashMap<>();
	private final Map<String, Integer> numbers = new HashMap<>();
	private final List<MethodNode> used = new ArrayList<>();
	private final Map<Label, Integer> labels = new HashMap<>();

	/** {@code context} is everything else that must change the hash, for example where the method is injected. */
	CodeHash(ClassNode owner, MethodNode method, String context) {
		super(Opcodes.ASM9);
		this.owner = owner;
		this.text = new StringBuilder(context);
		for (MethodNode own : owner.methods) ownMethods.put(own.name + own.desc, own);
		number(method);

		for (int i = 0; i < used.size(); i++) {
			MethodNode next = used.get(i);
			add("method", next.access, next.desc);
			next.instructions.accept(this);
			next.tryCatchBlocks.forEach(block -> add("try", label(block.start.getLabel()), label(block.end.getLabel()), label(block.handler.getLabel()), block.type));
		}
	}

	String digits() {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest).substring(0, LENGTH);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e); // every Java has it
		}
	}

	/** The other methods of the class that take part. */
	List<MethodNode> helpers() {
		return used.subList(1, used.size());
	}

	private int number(MethodNode method) {
		return numbers.computeIfAbsent(method.name + method.desc, key -> {
			used.add(method);
			return used.size();
		});
	}

	private Object method(String owner, String name, String desc) {
		MethodNode own = owner.equals(this.owner.name) ? ownMethods.get(name + desc) : null;
		return own != null ? number(own) : owner + '.' + name + desc;
	}

	private int label(Label label) {
		return labels.computeIfAbsent(label, key -> labels.size());
	}

	private Object constant(Object value) {
		if (value instanceof Handle handle) return handle.getTag() + " " + method(handle.getOwner(), handle.getName(), handle.getDesc());
		return value.getClass().getSimpleName() + ' ' + value;
	}

	private void add(Object... parts) {
		text.append('\n');
		for (Object part : parts) text.append(part).append(' ');
	}

	@Override
	public void visitInsn(int opcode) {
		add(opcode);
	}

	@Override
	public void visitIntInsn(int opcode, int operand) {
		add(opcode, operand);
	}

	@Override
	public void visitVarInsn(int opcode, int index) {
		add(opcode, index);
	}

	@Override
	public void visitTypeInsn(int opcode, String type) {
		add(opcode, type);
	}

	@Override
	public void visitFieldInsn(int opcode, String owner, String name, String desc) {
		add(opcode, owner, name, desc);
	}

	@Override
	public void visitMethodInsn(int opcode, String owner, String name, String desc, boolean isInterface) {
		add(opcode, method(owner, name, desc));
	}

	@Override
	public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... arguments) {
		add("dynamic", name, desc, constant(bootstrap));
		for (Object argument : arguments) add(constant(argument));
	}

	@Override
	public void visitJumpInsn(int opcode, Label label) {
		add(opcode, label(label));
	}

	@Override
	public void visitLabel(Label label) {
		add("label", label(label));
	}

	@Override
	public void visitLdcInsn(Object value) {
		add("constant", constant(value));
	}

	@Override
	public void visitIincInsn(int index, int increment) {
		add("add", index, increment);
	}

	@Override
	public void visitTableSwitchInsn(int min, int max, Label otherwise, Label... cases) {
		add("table", min, max, label(otherwise));
		for (Label target : cases) add(label(target));
	}

	@Override
	public void visitLookupSwitchInsn(Label otherwise, int[] keys, Label[] cases) {
		add("lookup", label(otherwise));
		for (int i = 0; i < keys.length; i++) add(keys[i], label(cases[i]));
	}

	@Override
	public void visitMultiANewArrayInsn(String desc, int dimensions) {
		add("array", desc, dimensions);
	}
}
